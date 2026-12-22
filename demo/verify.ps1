param([string]$Base = 'http://127.0.0.1:18081/api/v1')

$ErrorActionPreference = 'Stop'
if ($Base -notmatch '^http://127\.0\.0\.1:\d+/api/v1$') {
    throw 'Use only the isolated, loopback portfolio stack.'
}

$password = 'Portfolio demo only!'
$restaurantId = 'd0000000-0000-4000-8000-000000000201'
$branchId = 'd0000000-0000-4000-8000-000000000301'
$itemId = 'd0000000-0000-4000-8000-000000000601'
$addressId = 'd0000000-0000-4000-8000-000000000901'
$driverId = 'd0000000-0000-4000-8000-000000000003'

function Call-Api($Browser, $Method, $Path, $Body = $null, $Expected = 200, $Extra = @{}) {
    $headers = @{} + $Extra
    if ($Browser.Token) { $headers['X-CSRF-TOKEN'] = $Browser.Token }
    $params = @{
        Uri = "$Base$Path"; Method = $Method
        Headers = $headers; SkipHttpErrorCheck = $true; TimeoutSec = 15
    }
    # Let Invoke-WebRequest create its own session on the first request.
    # This works before the web cmdlet's implementation types are loaded.
    if ($Browser.Session) {
        $params.WebSession = $Browser.Session
    } else {
        $params.SessionVariable = 'newSession'
    }
    if ($null -ne $Body) {
        $params.Body = ConvertTo-Json $Body -Depth 8 -Compress
        $params.ContentType = 'application/json'
    }
    $response = Invoke-WebRequest @params
    if (-not $Browser.Session) { $Browser.Session = $newSession }
    if ([int]$response.StatusCode -ne $Expected) {
        throw "$Method $Path expected $Expected, got $($response.StatusCode)"
    }
    Write-Host "PASS $Expected $Method $Path"
    if ($response.Content) { return $response.Content | ConvertFrom-Json }
}

function Sign-In($Email, $Role, $ExpectedId) {
    $browser = @{ Session = $null; Token = $null }
    $browser.Token = (Call-Api $browser GET '/auth/csrf').token
    $null = Call-Api $browser POST '/auth/session' @{ email = $Email; password = $password } 204
    $browser.Token = (Call-Api $browser GET '/auth/csrf').token
    $me = Call-Api $browser GET '/users/me'
    if ($me.id -ne $ExpectedId -or $Role -notin $me.roles) { throw "Unexpected portfolio identity: $Role" }
    return $browser
}

$customer = Sign-In 'customer@portfolio.example.test' 'CUSTOMER' 'd0000000-0000-4000-8000-000000000001'
$owner = Sign-In 'owner@portfolio.example.test' 'RESTAURANT_OWNER' 'd0000000-0000-4000-8000-000000000002'
$driver = Sign-In 'driver@portfolio.example.test' 'DRIVER' $driverId
$admin = Sign-In 'admin@portfolio.example.test' 'ADMIN' 'd0000000-0000-4000-8000-000000000004'

# Do not overwrite a cart or assignment left open by a person demonstrating the app.
$null = Call-Api $customer GET '/cart' $null 204
if ((Call-Api $driver GET '/driver/profile').state -ne 'AVAILABLE') {
    throw 'Finish the existing demo delivery or make the driver available first.'
}
$null = Call-Api $customer GET '/admin/users' $null 403
$null = Call-Api $owner GET '/driver/profile' $null 403
$null = Call-Api $owner GET '/restaurant-operations/context'

$cart = Call-Api $customer POST '/cart/items' @{ branchId = $branchId; menuItemId = $itemId; quantity = 1 } 201
$purchase = @{ cartId = $cart.id; cartVersion = $cart.version; savedAddressId = $addressId; paymentMethod = 'CASH' }
$quote = Call-Api $customer POST '/checkout/quote' $purchase
if ($quote.finalTotal -ne 145 -or $quote.currency -ne 'EGP') { throw 'Unexpected fixture quote' }
$key = @{ 'Idempotency-Key' = [Guid]::NewGuid().ToString() }
$unconfirmed = Call-Api $customer POST '/checkout' $purchase 409 $key
if ($unconfirmed.code -ne 'QUOTE_CONFIRMATION_REQUIRED') { throw 'Quote confirmation was not enforced' }
$purchase.quoteVersion = $quote.version
$receipt = Call-Api $customer POST '/checkout' $purchase 201 $key
$replay = Call-Api $customer POST '/checkout' $purchase 201 $key
if (($replay | ConvertTo-Json -Depth 8 -Compress) -cne ($receipt | ConvertTo-Json -Depth 8 -Compress)) {
    throw 'Replay did not recover the original checkout receipt'
}
$stale = Call-Api $customer POST '/checkout' $purchase 409 @{ 'Idempotency-Key' = [Guid]::NewGuid().ToString() }
if ($stale.code -ne 'STALE_CART') { throw 'A consumed cart was not refused' }
$orderId = $receipt.orderId

$details = Call-Api $owner GET "/restaurant-orders/$orderId"
$accepted = Call-Api $owner POST "/restaurant-orders/$orderId/accept" @{ version = $details.order.version }
$null = Call-Api $owner POST "/restaurant-orders/$orderId/accept" @{ version = $details.order.version } 409
$preparing = Call-Api $owner POST "/restaurant-orders/$orderId/start-preparation" @{ version = $accepted.version }
$ready = Call-Api $owner POST "/restaurant-orders/$orderId/ready-for-pickup" @{ version = $preparing.version }

$null = Call-Api $admin POST '/admin/delivery-assignments' @{ orderId = $orderId; driverId = $driverId; orderVersion = $ready.version }
$assigned = Call-Api $driver GET "/driver/orders/$orderId"
$picked = Call-Api $driver POST "/driver/orders/$orderId/pickup" @{ orderVersion = $assigned.orderVersion; assignmentVersion = $assigned.assignmentVersion }
$completion = Call-Api $driver POST "/driver/orders/$orderId/deliver" @{ orderVersion = $picked.orderVersion; assignmentVersion = $picked.assignmentVersion }
if ($completion.orderStatus -ne 'DELIVERED' -or $completion.paymentStatus -ne 'PAID' -or
    $completion.assignmentStatus -ne 'COMPLETED' -or $completion.driverState -ne 'AVAILABLE') {
    throw 'Delivery did not close order, cash, assignment and driver state together'
}

$customerOrder = Call-Api $customer GET "/orders/$orderId"
$supportOrder = Call-Api $admin GET "/admin/orders/$orderId"
if ($customerOrder.order.status -ne 'DELIVERED' -or $customerOrder.payment.status -ne 'PAID' -or
    $supportOrder.order.payment.amount -ne 145 -or $supportOrder.order.payment.cashCollectibleAmount -ne 0) {
    throw 'Final customer and admin financial views disagree'
}
$null = Call-Api $customer GET '/notifications'
$null = Call-Api $customer POST "/orders/$orderId/review" @{ rating = 5; comment = 'Synthetic portfolio demonstration' } 201
$null = Call-Api $customer PUT "/favorites/$restaurantId" $null 204
Write-Host "PORTFOLIO PASS: all four workspaces, order $orderId, 145 EGP paid, collectible 0 EGP"
