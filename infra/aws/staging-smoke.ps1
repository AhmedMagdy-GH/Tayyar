# Runs only on the approved synthetic staging fixture and never uses production sessions.
$ErrorActionPreference = 'Stop'
if ($env:DEPLOY_TARGET -ne 'staging') { throw 'Synthetic fixture smoke is staging-only.' }
$origin = [Uri] $env:TAYYAR_STAGING_ORIGIN
if ($origin.Scheme -ne 'https' -or $origin.UserInfo -or $origin.AbsolutePath -ne '/' -or $origin.Query -or $origin.Fragment) {
    throw 'Use the approved staging HTTPS origin with no path, query, or credentials.'
}
$base = $origin.GetLeftPart([UriPartial]::Authority) + '/api/v1'
try {
    $fixture = $env:TAYYAR_SMOKE_FIXTURE | ConvertFrom-Json -ErrorAction Stop
    $sessions = $env:TAYYAR_SMOKE_SESSIONS | ConvertFrom-Json -ErrorAction Stop
} catch { throw 'The staging synthetic fixture or its short-lived sessions are unavailable.' }

function Browser { @{ Web = [Microsoft.PowerShell.Commands.WebRequestSession]::new(); Csrf = $null } }
function Call($Browser, $Method, $Path, $Body = $null, $Expected = 200, $Extra = @{}) {
    $headers = @{} + $Extra
    if ($Browser.Csrf) { $headers['X-CSRF-TOKEN'] = $Browser.Csrf }
    $request = @{
        Uri = "$base$Path"; Method = $Method; WebSession = $Browser.Web; Headers = $headers
        TimeoutSec = 12; MaximumRedirection = 0; SkipHttpErrorCheck = $true
    }
    if ($null -ne $Body) {
        $request.Body = ConvertTo-Json $Body -Depth 10 -Compress
        $request.ContentType = 'application/json'
    }
    $response = Invoke-WebRequest @request
    if ([int] $response.StatusCode -ne $Expected) { throw "Unexpected status $($response.StatusCode) from $Method $Path." }
    if ($response.Content) { $response.Content | ConvertFrom-Json }
}
function Csrf($Browser) { $Browser.Csrf = (Call $Browser GET '/auth/csrf').token }
function ActorSession($Name) {
    $value = $sessions.$Name
    if (!$value -or $value -notmatch '^[A-Za-z0-9%=_-]+$') { throw "Missing synthetic $Name session." }
    $browser = Browser
    $browser.Web.Cookies.Add($origin, [System.Net.Cookie]::new('SESSION', $value, '/'))
    return $browser
}
function ReadyActor($Name, $Role, $ExpectedId) {
    $browser = ActorSession $Name
    $principal = Call $browser GET '/users/me'
    if ($Role -notin $principal.roles -or $principal.id -ne $ExpectedId) { throw "Unexpected synthetic $Name principal." }
    Csrf $browser
    return $browser
}

foreach ($field in @('restaurantId','branchId','menuItemId','zoneId','ownerId','driverId','adminId')) {
    $candidate = [Guid]::Empty
    if (![Guid]::TryParse([string] $fixture.$field, [ref] $candidate) -or $candidate -eq [Guid]::Empty) { throw "Invalid synthetic fixture field $field." }
}

$pending = ActorSession 'adminPasswordOnly'
$passwordPrincipal = Call $pending GET '/users/me'
$passwordStage = Call $pending GET '/admin-mfa/status'
if ($passwordPrincipal.id -ne $fixture.adminId -or 'ADMIN' -in $passwordPrincipal.roles -or
    !$passwordPrincipal.administratorMfaPending -or !$passwordStage.staged) {
    throw 'The staging password-only session must belong to the synthetic administrator and lack administrator privileges.'
}
$null = Call $pending GET '/admin/users' $null 403
$null = Call $pending GET '/admin-mfa/keys' $null 403

$admin = ReadyActor 'admin' 'ADMIN' $fixture.adminId
$privilegedStage = Call $admin GET '/admin-mfa/status'
if ($privilegedStage.staged -or !$privilegedStage.enrolled -or !$privilegedStage.fresh -or $privilegedStage.keyCount -lt 2) {
    throw 'The synthetic administrator must complete fresh passkey verification with two enrolled credentials.'
}
$null = Call $admin GET '/admin/users'
Write-Host 'PASS staging password-only denial and fresh administrator passkey authorization.'
$owner = ReadyActor 'owner' 'RESTAURANT_OWNER' $fixture.ownerId
$driver = ReadyActor 'driver' 'DRIVER' $fixture.driverId
if ((Call $driver GET '/driver/profile').state -ne 'AVAILABLE') { throw 'The staging synthetic driver must be available before the smoke starts.' }

$customer = Browser
Csrf $customer
$email = "stage-smoke-$([Guid]::NewGuid().ToString('N'))@example.test"
$password = "Secure staging $([Guid]::NewGuid())!"
$null = Call $customer POST '/auth/registrations' @{ email = $email; password = $password; fullName = 'Synthetic release smoke customer' } 201
$null = Call $customer POST '/auth/session' @{ email = $email; password = $password } 204
Csrf $customer
$address = Call $customer POST '/users/me/addresses' @{ label = 'Synthetic'; street = 'Staging Road'; building = '1'; city = 'Cairo'; countryCode = 'EG' } 201
$address = Call $customer PUT "/users/me/addresses/$($address.id)/delivery-zone" @{
    deliveryZoneId = $fixture.zoneId; version = $address.version
}
$cart = Call $customer POST '/cart/items' @{ branchId = $fixture.branchId; menuItemId = $fixture.menuItemId; quantity = 1 } 201
$selection = @{ cartId = $cart.id; cartVersion = $cart.version; savedAddressId = $address.id; paymentMethod = 'CASH' }
$selection.quoteVersion = (Call $customer POST '/checkout/quote' $selection).version
if (!$selection.quoteVersion) { throw 'Checkout quote did not supply a version.' }
$headers = @{ 'Idempotency-Key' = [Guid]::NewGuid().ToString() }
$created = Call $customer POST '/checkout' $selection 201 $headers
$replay = Call $customer POST '/checkout' $selection 201 $headers
if (!$created.orderId -or $created.orderId -ne $replay.orderId) { throw 'Checkout replay did not recover the committed receipt.' }
$orderId = $created.orderId

$order = (Call $owner GET "/restaurant-orders/$orderId").order
foreach ($operation in @('accept','start-preparation','ready-for-pickup')) {
    $order = Call $owner POST "/restaurant-orders/$orderId/$operation" @{ version = $order.version }
}
$null = Call $admin POST '/admin/delivery-assignments' @{ orderId = $orderId; driverId = $fixture.driverId; orderVersion = $order.version }
$assigned = Call $driver GET "/driver/orders/$orderId"
$picked = Call $driver POST "/driver/orders/$orderId/pickup" @{ orderVersion = $assigned.orderVersion; assignmentVersion = $assigned.assignmentVersion }
$delivered = Call $driver POST "/driver/orders/$orderId/deliver" @{ orderVersion = $picked.orderVersion; assignmentVersion = $picked.assignmentVersion }
$customerOrder = Call $customer GET "/orders/$orderId"
if ($delivered.orderStatus -ne 'DELIVERED' -or $delivered.paymentStatus -ne 'PAID' -or
    $delivered.assignmentStatus -ne 'COMPLETED' -or $customerOrder.order.status -ne 'DELIVERED' -or
    $customerOrder.payment.status -ne 'PAID') { throw 'The staged cash journey did not close consistently.' }

$events = Call $customer GET '/notifications'
if (!$events.items.Where({ $_.type -eq 'ORDER_DELIVERED' -and $_.relatedEntityId -eq $orderId })) {
    throw 'The customer did not receive a persistent delivery notification.'
}
Write-Host 'PASS staging synthetic customer checkout, restaurant fulfillment, admin dispatch and driver delivery.'
