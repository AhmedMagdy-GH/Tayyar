# Backend file coverage checklist

Scope is every tracked file below `backend/` at audited commit `691c399`. Physical line counts include blanks. The checklist is a static-review inventory. Execution evidence is tracked in the main audit. All 219 production Java files subsequently received a full-content read. The per-file log records every completed Java path and module. The classification table below preserves the original targeted depth and companion scope for comparison. [Full-content review log](https://github.com/AhmedMagdy-GH/Tayyar/blob/131ead22dd10ade19bf9f967f9d3bd6fc8729230/docs/audit/backend-deep-progress.md)

- **Targeted** means a substantive workflow, contract, finding, or representative assertion was traced in this file. Other methods, tests, and cases may still require detailed review.
- **Screened** means the file was inventoried and screened for class/record and request boundaries, authorization and transaction annotations, SQL and throws. Further line-by-line inspection remains open.
- **Inventory** means the file was enumerated. Individual behavior and every assertion remain unverified here.
- **Companion** means the file was inventoried and detailed assessment belongs to the database, deployment, security, or verification companion work. Refer to the companion audit for its detailed coverage.

| Area | Files | Targeted | Screened | Inventory | Companion |
|---|---:|---:|---:|---:|---:|
| Bootstrap | 1 | 0 | 1 | 0 | 0 |
| address | 8 | 3 | 5 | 0 | 0 |
| admin | 6 | 2 | 4 | 0 | 0 |
| auth | 17 | 2 | 15 | 0 | 0 |
| branch | 13 | 5 | 8 | 0 | 0 |
| cart | 11 | 5 | 6 | 0 | 0 |
| checkout | 7 | 5 | 2 | 0 | 0 |
| common.api | 6 | 4 | 2 | 0 | 0 |
| delivery.dispatch | 16 | 5 | 11 | 0 | 0 |
| delivery.zone | 16 | 5 | 11 | 0 | 0 |
| discovery | 7 | 2 | 5 | 0 | 0 |
| favorite | 7 | 2 | 5 | 0 | 0 |
| health | 2 | 0 | 2 | 0 | 0 |
| menu | 12 | 4 | 8 | 0 | 0 |
| notification | 9 | 2 | 7 | 0 | 0 |
| operations | 4 | 4 | 0 | 0 | 0 |
| order | 19 | 9 | 10 | 0 | 0 |
| payment | 8 | 3 | 5 | 0 | 0 |
| promotion | 9 | 3 | 6 | 0 | 0 |
| readmodel.restaurant | 1 | 1 | 0 | 0 | 0 |
| restaurant | 24 | 6 | 18 | 0 | 0 |
| review | 8 | 2 | 6 | 0 | 0 |
| user | 8 | 0 | 8 | 0 | 0 |
| Backend tests and fixtures | 39 | 8 | 0 | 31 | 0 |
| Build, deployment, and profiles | 13 | 2 | 0 | 0 | 11 |
| Flyway migrations | 19 | 7 | 0 | 0 | 12 |
| Total | 290 | 91 | 145 | 31 | 23 |

## Per-file inventory

### Bootstrap

| File | Lines | Review status |
|---|---:|---|
| [BackendApplication.java](../../backend/src/main/java/com/tayyar/BackendApplication.java) | 13 | Screened |

### address

| File | Lines | Review status |
|---|---:|---|
| [AddressController.java](../../backend/src/main/java/com/tayyar/address/AddressController.java) | 78 | Screened |
| [AddressDtos.java](../../backend/src/main/java/com/tayyar/address/AddressDtos.java) | 54 | Screened |
| [AddressException.java](../../backend/src/main/java/com/tayyar/address/AddressException.java) | 28 | Screened |
| [AddressExceptionHandler.java](../../backend/src/main/java/com/tayyar/address/AddressExceptionHandler.java) | 31 | Screened |
| [AddressJournal.java](../../backend/src/main/java/com/tayyar/address/AddressJournal.java) | 31 | Targeted |
| [AddressRepository.java](../../backend/src/main/java/com/tayyar/address/AddressRepository.java) | 24 | Screened |
| [AddressService.java](../../backend/src/main/java/com/tayyar/address/AddressService.java) | 119 | Targeted |
| [CustomerAddress.java](../../backend/src/main/java/com/tayyar/address/CustomerAddress.java) | 149 | Targeted |

### admin

| File | Lines | Review status |
|---|---:|---|
| [AdminController.java](../../backend/src/main/java/com/tayyar/admin/AdminController.java) | 82 | Screened |
| [AdminDtos.java](../../backend/src/main/java/com/tayyar/admin/AdminDtos.java) | 79 | Screened |
| [AdminException.java](../../backend/src/main/java/com/tayyar/admin/AdminException.java) | 27 | Screened |
| [AdminExceptionHandler.java](../../backend/src/main/java/com/tayyar/admin/AdminExceptionHandler.java) | 25 | Screened |
| [AdminQuery.java](../../backend/src/main/java/com/tayyar/admin/AdminQuery.java) | 162 | Targeted |
| [AdminService.java](../../backend/src/main/java/com/tayyar/admin/AdminService.java) | 111 | Targeted |

### auth

| File | Lines | Review status |
|---|---:|---|
| [AuthController.java](../../backend/src/main/java/com/tayyar/auth/AuthController.java) | 60 | Screened |
| [AuthRateLimiter.java](../../backend/src/main/java/com/tayyar/auth/AuthRateLimiter.java) | 64 | Targeted |
| [EmailAddress.java](../../backend/src/main/java/com/tayyar/auth/EmailAddress.java) | 11 | Screened |
| [IdentityAuthenticationManager.java](../../backend/src/main/java/com/tayyar/auth/IdentityAuthenticationManager.java) | 52 | Screened |
| [IdentityException.java](../../backend/src/main/java/com/tayyar/auth/IdentityException.java) | 22 | Screened |
| [IdentityExceptionHandler.java](../../backend/src/main/java/com/tayyar/auth/IdentityExceptionHandler.java) | 49 | Screened |
| [IdentityProperties.java](../../backend/src/main/java/com/tayyar/auth/IdentityProperties.java) | 24 | Screened |
| [IdentitySecurityConfiguration.java](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java) | 200 | Targeted |
| [LoginRequest.java](../../backend/src/main/java/com/tayyar/auth/LoginRequest.java) | 15 | Screened |
| [PasswordValidator.java](../../backend/src/main/java/com/tayyar/auth/PasswordValidator.java) | 14 | Screened |
| [RegistrationRequest.java](../../backend/src/main/java/com/tayyar/auth/RegistrationRequest.java) | 21 | Screened |
| [RegistrationService.java](../../backend/src/main/java/com/tayyar/auth/RegistrationService.java) | 52 | Screened |
| [SecurityErrorWriter.java](../../backend/src/main/java/com/tayyar/auth/SecurityErrorWriter.java) | 44 | Screened |
| [SessionLoginService.java](../../backend/src/main/java/com/tayyar/auth/SessionLoginService.java) | 38 | Screened |
| [SessionPrincipal.java](../../backend/src/main/java/com/tayyar/auth/SessionPrincipal.java) | 20 | Screened |
| [SessionValidityFilter.java](../../backend/src/main/java/com/tayyar/auth/SessionValidityFilter.java) | 61 | Screened |
| [ValidPassword.java](../../backend/src/main/java/com/tayyar/auth/ValidPassword.java) | 17 | Screened |

### branch

| File | Lines | Review status |
|---|---:|---|
| [Branch.java](../../backend/src/main/java/com/tayyar/branch/Branch.java) | 163 | Screened |
| [BranchController.java](../../backend/src/main/java/com/tayyar/branch/BranchController.java) | 126 | Screened |
| [BranchDtos.java](../../backend/src/main/java/com/tayyar/branch/BranchDtos.java) | 77 | Screened |
| [BranchException.java](../../backend/src/main/java/com/tayyar/branch/BranchException.java) | 32 | Screened |
| [BranchExceptionHandler.java](../../backend/src/main/java/com/tayyar/branch/BranchExceptionHandler.java) | 31 | Screened |
| [BranchJournal.java](../../backend/src/main/java/com/tayyar/branch/BranchJournal.java) | 145 | Targeted |
| [BranchReadSql.java](../../backend/src/main/java/com/tayyar/branch/BranchReadSql.java) | 19 | Targeted |
| [BranchRepository.java](../../backend/src/main/java/com/tayyar/branch/BranchRepository.java) | 20 | Screened |
| [BranchRules.java](../../backend/src/main/java/com/tayyar/branch/BranchRules.java) | 59 | Targeted |
| [BranchScheduleQuery.java](../../backend/src/main/java/com/tayyar/branch/BranchScheduleQuery.java) | 30 | Targeted |
| [BranchService.java](../../backend/src/main/java/com/tayyar/branch/BranchService.java) | 169 | Targeted |
| [BranchStatus.java](../../backend/src/main/java/com/tayyar/branch/BranchStatus.java) | 6 | Screened |
| [DeliveryModel.java](../../backend/src/main/java/com/tayyar/branch/DeliveryModel.java) | 10 | Screened |

### cart

| File | Lines | Review status |
|---|---:|---|
| [CartCheckout.java](../../backend/src/main/java/com/tayyar/cart/CartCheckout.java) | 52 | Targeted |
| [CartController.java](../../backend/src/main/java/com/tayyar/cart/CartController.java) | 86 | Screened |
| [CartDtos.java](../../backend/src/main/java/com/tayyar/cart/CartDtos.java) | 66 | Screened |
| [CartException.java](../../backend/src/main/java/com/tayyar/cart/CartException.java) | 43 | Screened |
| [CartExceptionHandler.java](../../backend/src/main/java/com/tayyar/cart/CartExceptionHandler.java) | 31 | Screened |
| [CartParameters.java](../../backend/src/main/java/com/tayyar/cart/CartParameters.java) | 49 | Screened |
| [CartQuery.java](../../backend/src/main/java/com/tayyar/cart/CartQuery.java) | 174 | Targeted |
| [CartRules.java](../../backend/src/main/java/com/tayyar/cart/CartRules.java) | 23 | Screened |
| [CartService.java](../../backend/src/main/java/com/tayyar/cart/CartService.java) | 176 | Targeted |
| [CartStore.java](../../backend/src/main/java/com/tayyar/cart/CartStore.java) | 220 | Targeted |
| [CartValidationLocks.java](../../backend/src/main/java/com/tayyar/cart/CartValidationLocks.java) | 36 | Targeted |

### checkout

| File | Lines | Review status |
|---|---:|---|
| [CheckoutController.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutController.java) | 62 | Targeted |
| [CheckoutDtos.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutDtos.java) | 41 | Screened |
| [CheckoutException.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutException.java) | 31 | Screened |
| [CheckoutExceptionHandler.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutExceptionHandler.java) | 42 | Targeted |
| [CheckoutQuoteTerms.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutQuoteTerms.java) | 35 | Targeted |
| [CheckoutService.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java) | 255 | Targeted |
| [CheckoutStore.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutStore.java) | 91 | Targeted |

### common.api

| File | Lines | Review status |
|---|---:|---|
| [ApiError.java](../../backend/src/main/java/com/tayyar/common/api/ApiError.java) | 9 | Screened |
| [ApiErrorController.java](../../backend/src/main/java/com/tayyar/common/api/ApiErrorController.java) | 30 | Targeted |
| [ApiExceptionHandler.java](../../backend/src/main/java/com/tayyar/common/api/ApiExceptionHandler.java) | 77 | Targeted |
| [RequestBodyTooLargeException.java](../../backend/src/main/java/com/tayyar/common/api/RequestBodyTooLargeException.java) | 9 | Screened |
| [RequestCorrelationFilter.java](../../backend/src/main/java/com/tayyar/common/api/RequestCorrelationFilter.java) | 54 | Targeted |
| [RequestSizeLimitFilter.java](../../backend/src/main/java/com/tayyar/common/api/RequestSizeLimitFilter.java) | 113 | Targeted |

### delivery.dispatch

| File | Lines | Review status |
|---|---:|---|
| [AdminDeliveryAssignmentController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AdminDeliveryAssignmentController.java) | 40 | Screened |
| [AdminDriverController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AdminDriverController.java) | 27 | Screened |
| [AssignmentStatus.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AssignmentStatus.java) | 7 | Screened |
| [DeliveryAssignmentService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DeliveryAssignmentService.java) | 57 | Targeted |
| [DeliveryRecoveryService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DeliveryRecoveryService.java) | 89 | Targeted |
| [DriverOperationsDtos.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsDtos.java) | 117 | Screened |
| [DriverOperationsException.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsException.java) | 35 | Screened |
| [DriverOperationsExceptionHandler.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsExceptionHandler.java) | 31 | Screened |
| [DriverOperationsParameters.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsParameters.java) | 34 | Screened |
| [DriverOperationsQuery.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsQuery.java) | 111 | Screened |
| [DriverOperationsStore.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsStore.java) | 249 | Targeted |
| [DriverOrderController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOrderController.java) | 53 | Screened |
| [DriverOrderService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOrderService.java) | 163 | Targeted |
| [DriverProfileController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverProfileController.java) | 39 | Screened |
| [DriverProfileService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverProfileService.java) | 66 | Targeted |
| [DriverState.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverState.java) | 7 | Screened |

### delivery.zone

| File | Lines | Review status |
|---|---:|---|
| [BranchDeliveryZone.java](../../backend/src/main/java/com/tayyar/delivery/zone/BranchDeliveryZone.java) | 64 | Screened |
| [BranchDeliveryZoneRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/BranchDeliveryZoneRepository.java) | 18 | Screened |
| [City.java](../../backend/src/main/java/com/tayyar/delivery/zone/City.java) | 33 | Screened |
| [CityRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/CityRepository.java) | 13 | Screened |
| [DeliveryController.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryController.java) | 125 | Targeted |
| [DeliveryDtos.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryDtos.java) | 81 | Screened |
| [DeliveryException.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryException.java) | 29 | Screened |
| [DeliveryExceptionHandler.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryExceptionHandler.java) | 31 | Screened |
| [DeliveryReadSql.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryReadSql.java) | 19 | Targeted |
| [DeliveryRecord.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryRecord.java) | 31 | Screened |
| [DeliveryRules.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryRules.java) | 38 | Screened |
| [DeliveryService.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryService.java) | 166 | Targeted |
| [DeliveryZone.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryZone.java) | 38 | Screened |
| [DeliveryZoneRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryZoneRepository.java) | 16 | Screened |
| [ServiceabilityQuery.java](../../backend/src/main/java/com/tayyar/delivery/zone/ServiceabilityQuery.java) | 109 | Targeted |
| [ServiceabilityService.java](../../backend/src/main/java/com/tayyar/delivery/zone/ServiceabilityService.java) | 31 | Targeted |

### discovery

| File | Lines | Review status |
|---|---:|---|
| [DiscoveryController.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryController.java) | 68 | Screened |
| [DiscoveryDtos.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryDtos.java) | 107 | Screened |
| [DiscoveryException.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryException.java) | 24 | Screened |
| [DiscoveryExceptionHandler.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryExceptionHandler.java) | 31 | Screened |
| [DiscoveryParameters.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryParameters.java) | 101 | Screened |
| [DiscoveryQuery.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java) | 372 | Targeted |
| [DiscoveryService.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryService.java) | 61 | Targeted |

### favorite

| File | Lines | Review status |
|---|---:|---|
| [FavoriteController.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteController.java) | 34 | Screened |
| [FavoriteDtos.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteDtos.java) | 10 | Screened |
| [FavoriteException.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteException.java) | 19 | Screened |
| [FavoriteExceptionHandler.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteExceptionHandler.java) | 21 | Screened |
| [FavoriteParameters.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteParameters.java) | 23 | Screened |
| [FavoriteService.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteService.java) | 22 | Targeted |
| [FavoriteStore.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteStore.java) | 45 | Targeted |

### health

| File | Lines | Review status |
|---|---:|---|
| [HealthController.java](../../backend/src/main/java/com/tayyar/health/HealthController.java) | 13 | Screened |
| [HealthResponse.java](../../backend/src/main/java/com/tayyar/health/HealthResponse.java) | 4 | Screened |

### menu

| File | Lines | Review status |
|---|---:|---|
| [Menu.java](../../backend/src/main/java/com/tayyar/menu/Menu.java) | 65 | Screened |
| [MenuCategory.java](../../backend/src/main/java/com/tayyar/menu/MenuCategory.java) | 40 | Screened |
| [MenuController.java](../../backend/src/main/java/com/tayyar/menu/MenuController.java) | 185 | Targeted |
| [MenuDtos.java](../../backend/src/main/java/com/tayyar/menu/MenuDtos.java) | 112 | Targeted |
| [MenuException.java](../../backend/src/main/java/com/tayyar/menu/MenuException.java) | 28 | Screened |
| [MenuExceptionHandler.java](../../backend/src/main/java/com/tayyar/menu/MenuExceptionHandler.java) | 31 | Screened |
| [MenuItem.java](../../backend/src/main/java/com/tayyar/menu/MenuItem.java) | 47 | Screened |
| [MenuJournal.java](../../backend/src/main/java/com/tayyar/menu/MenuJournal.java) | 344 | Targeted |
| [MenuReadSql.java](../../backend/src/main/java/com/tayyar/menu/MenuReadSql.java) | 10 | Screened |
| [MenuRepository.java](../../backend/src/main/java/com/tayyar/menu/MenuRepository.java) | 16 | Screened |
| [MenuRules.java](../../backend/src/main/java/com/tayyar/menu/MenuRules.java) | 14 | Screened |
| [MenuService.java](../../backend/src/main/java/com/tayyar/menu/MenuService.java) | 177 | Targeted |

### notification

| File | Lines | Review status |
|---|---:|---|
| [NotificationController.java](../../backend/src/main/java/com/tayyar/notification/NotificationController.java) | 54 | Screened |
| [NotificationDtos.java](../../backend/src/main/java/com/tayyar/notification/NotificationDtos.java) | 36 | Screened |
| [NotificationException.java](../../backend/src/main/java/com/tayyar/notification/NotificationException.java) | 26 | Screened |
| [NotificationExceptionHandler.java](../../backend/src/main/java/com/tayyar/notification/NotificationExceptionHandler.java) | 22 | Screened |
| [NotificationParameters.java](../../backend/src/main/java/com/tayyar/notification/NotificationParameters.java) | 42 | Screened |
| [NotificationService.java](../../backend/src/main/java/com/tayyar/notification/NotificationService.java) | 96 | Targeted |
| [NotificationStore.java](../../backend/src/main/java/com/tayyar/notification/NotificationStore.java) | 100 | Targeted |
| [NotificationType.java](../../backend/src/main/java/com/tayyar/notification/NotificationType.java) | 14 | Screened |
| [RelatedEntityType.java](../../backend/src/main/java/com/tayyar/notification/RelatedEntityType.java) | 7 | Screened |

### operations

| File | Lines | Review status |
|---|---:|---|
| [CheckoutMetrics.java](../../backend/src/main/java/com/tayyar/operations/CheckoutMetrics.java) | 26 | Targeted |
| [MigrationExitRunner.java](../../backend/src/main/java/com/tayyar/operations/MigrationExitRunner.java) | 24 | Targeted |
| [OperationsConfiguration.java](../../backend/src/main/java/com/tayyar/operations/OperationsConfiguration.java) | 71 | Targeted |
| [OperationsProperties.java](../../backend/src/main/java/com/tayyar/operations/OperationsProperties.java) | 43 | Targeted |

### order

| File | Lines | Review status |
|---|---:|---|
| [CustomerOrderController.java](../../backend/src/main/java/com/tayyar/order/CustomerOrderController.java) | 45 | Screened |
| [CustomerOrderOperationsService.java](../../backend/src/main/java/com/tayyar/order/CustomerOrderOperationsService.java) | 65 | Targeted |
| [MoneyRules.java](../../backend/src/main/java/com/tayyar/order/MoneyRules.java) | 20 | Screened |
| [OrderDtos.java](../../backend/src/main/java/com/tayyar/order/OrderDtos.java) | 76 | Screened |
| [OrderException.java](../../backend/src/main/java/com/tayyar/order/OrderException.java) | 28 | Screened |
| [OrderFulfillment.java](../../backend/src/main/java/com/tayyar/order/OrderFulfillment.java) | 14 | Screened |
| [OrderOperationsAccess.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsAccess.java) | 114 | Targeted |
| [OrderOperationsDtos.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsDtos.java) | 81 | Screened |
| [OrderOperationsException.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsException.java) | 35 | Screened |
| [OrderOperationsExceptionHandler.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsExceptionHandler.java) | 31 | Screened |
| [OrderOperationsParameters.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsParameters.java) | 72 | Targeted |
| [OrderOperationsQuery.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsQuery.java) | 198 | Targeted |
| [OrderRules.java](../../backend/src/main/java/com/tayyar/order/OrderRules.java) | 53 | Targeted |
| [OrderService.java](../../backend/src/main/java/com/tayyar/order/OrderService.java) | 179 | Targeted |
| [OrderStatus.java](../../backend/src/main/java/com/tayyar/order/OrderStatus.java) | 22 | Targeted |
| [OrderStore.java](../../backend/src/main/java/com/tayyar/order/OrderStore.java) | 251 | Targeted |
| [RestaurantOrderController.java](../../backend/src/main/java/com/tayyar/order/RestaurantOrderController.java) | 76 | Screened |
| [RestaurantOrderOperationsService.java](../../backend/src/main/java/com/tayyar/order/RestaurantOrderOperationsService.java) | 101 | Targeted |
| [TransitionActor.java](../../backend/src/main/java/com/tayyar/order/TransitionActor.java) | 30 | Screened |

### payment

| File | Lines | Review status |
|---|---:|---|
| [PaymentDtos.java](../../backend/src/main/java/com/tayyar/payment/PaymentDtos.java) | 36 | Screened |
| [PaymentException.java](../../backend/src/main/java/com/tayyar/payment/PaymentException.java) | 28 | Screened |
| [PaymentFulfillment.java](../../backend/src/main/java/com/tayyar/payment/PaymentFulfillment.java) | 16 | Screened |
| [PaymentMethod.java](../../backend/src/main/java/com/tayyar/payment/PaymentMethod.java) | 6 | Screened |
| [PaymentRules.java](../../backend/src/main/java/com/tayyar/payment/PaymentRules.java) | 44 | Targeted |
| [PaymentService.java](../../backend/src/main/java/com/tayyar/payment/PaymentService.java) | 92 | Targeted |
| [PaymentStatus.java](../../backend/src/main/java/com/tayyar/payment/PaymentStatus.java) | 10 | Screened |
| [PaymentStore.java](../../backend/src/main/java/com/tayyar/payment/PaymentStore.java) | 154 | Targeted |

### promotion

| File | Lines | Review status |
|---|---:|---|
| [DiscountType.java](../../backend/src/main/java/com/tayyar/promotion/DiscountType.java) | 6 | Screened |
| [PromotionController.java](../../backend/src/main/java/com/tayyar/promotion/PromotionController.java) | 48 | Screened |
| [PromotionDtos.java](../../backend/src/main/java/com/tayyar/promotion/PromotionDtos.java) | 67 | Screened |
| [PromotionEvaluator.java](../../backend/src/main/java/com/tayyar/promotion/PromotionEvaluator.java) | 48 | Targeted |
| [PromotionException.java](../../backend/src/main/java/com/tayyar/promotion/PromotionException.java) | 29 | Screened |
| [PromotionExceptionHandler.java](../../backend/src/main/java/com/tayyar/promotion/PromotionExceptionHandler.java) | 22 | Screened |
| [PromotionRules.java](../../backend/src/main/java/com/tayyar/promotion/PromotionRules.java) | 71 | Screened |
| [PromotionService.java](../../backend/src/main/java/com/tayyar/promotion/PromotionService.java) | 72 | Targeted |
| [PromotionStore.java](../../backend/src/main/java/com/tayyar/promotion/PromotionStore.java) | 134 | Targeted |

### readmodel.restaurant

| File | Lines | Review status |
|---|---:|---|
| [JdbcRestaurantOperationsReadModel.java](../../backend/src/main/java/com/tayyar/readmodel/restaurant/JdbcRestaurantOperationsReadModel.java) | 120 | Targeted |

### restaurant

| File | Lines | Review status |
|---|---:|---|
| [ApplicationController.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationController.java) | 72 | Screened |
| [ApplicationRepository.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationRepository.java) | 13 | Screened |
| [ApplicationService.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationService.java) | 142 | Targeted |
| [ApplicationStatus.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationStatus.java) | 7 | Screened |
| [ManagedRestaurantAccess.java](../../backend/src/main/java/com/tayyar/restaurant/ManagedRestaurantAccess.java) | 10 | Screened |
| [Restaurant.java](../../backend/src/main/java/com/tayyar/restaurant/Restaurant.java) | 91 | Screened |
| [RestaurantAdminController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantAdminController.java) | 93 | Screened |
| [RestaurantApplication.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantApplication.java) | 76 | Screened |
| [RestaurantController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantController.java) | 53 | Screened |
| [RestaurantDtos.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantDtos.java) | 102 | Screened |
| [RestaurantException.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantException.java) | 34 | Screened |
| [RestaurantExceptionHandler.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantExceptionHandler.java) | 31 | Screened |
| [RestaurantJournal.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantJournal.java) | 298 | Targeted |
| [RestaurantOperationsController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsController.java) | 28 | Screened |
| [RestaurantOperationsDtos.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsDtos.java) | 45 | Screened |
| [RestaurantOperationsReadModel.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsReadModel.java) | 9 | Screened |
| [RestaurantOperationsService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsService.java) | 26 | Targeted |
| [RestaurantRepository.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantRepository.java) | 13 | Screened |
| [RestaurantService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantService.java) | 94 | Targeted |
| [RestaurantStaffController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffController.java) | 64 | Screened |
| [RestaurantStaffService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffService.java) | 72 | Targeted |
| [RestaurantStaffStore.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffStore.java) | 174 | Targeted |
| [RestaurantStatus.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStatus.java) | 6 | Screened |
| [ReviewOutcome.java](../../backend/src/main/java/com/tayyar/restaurant/ReviewOutcome.java) | 6 | Screened |

### review

| File | Lines | Review status |
|---|---:|---|
| [ReviewController.java](../../backend/src/main/java/com/tayyar/review/ReviewController.java) | 40 | Screened |
| [ReviewDtos.java](../../backend/src/main/java/com/tayyar/review/ReviewDtos.java) | 34 | Screened |
| [ReviewException.java](../../backend/src/main/java/com/tayyar/review/ReviewException.java) | 33 | Screened |
| [ReviewExceptionHandler.java](../../backend/src/main/java/com/tayyar/review/ReviewExceptionHandler.java) | 21 | Screened |
| [ReviewParameters.java](../../backend/src/main/java/com/tayyar/review/ReviewParameters.java) | 25 | Screened |
| [ReviewService.java](../../backend/src/main/java/com/tayyar/review/ReviewService.java) | 45 | Targeted |
| [ReviewStatus.java](../../backend/src/main/java/com/tayyar/review/ReviewStatus.java) | 3 | Screened |
| [ReviewStore.java](../../backend/src/main/java/com/tayyar/review/ReviewStore.java) | 96 | Targeted |

### user

| File | Lines | Review status |
|---|---:|---|
| [AccountStatus.java](../../backend/src/main/java/com/tayyar/user/AccountStatus.java) | 7 | Screened |
| [CurrentUserController.java](../../backend/src/main/java/com/tayyar/user/CurrentUserController.java) | 25 | Screened |
| [RestaurantOwnerRoleService.java](../../backend/src/main/java/com/tayyar/user/RestaurantOwnerRoleService.java) | 35 | Screened |
| [RestaurantStaffRoleService.java](../../backend/src/main/java/com/tayyar/user/RestaurantStaffRoleService.java) | 35 | Screened |
| [Role.java](../../backend/src/main/java/com/tayyar/user/Role.java) | 9 | Screened |
| [User.java](../../backend/src/main/java/com/tayyar/user/User.java) | 98 | Screened |
| [UserRepository.java](../../backend/src/main/java/com/tayyar/user/UserRepository.java) | 22 | Screened |
| [UserResponse.java](../../backend/src/main/java/com/tayyar/user/UserResponse.java) | 23 | Screened |

### Backend tests and fixtures

| File | Lines | Review status |
|---|---:|---|
| [BackendApplicationIT.java](../../backend/src/test/java/com/tayyar/BackendApplicationIT.java) | 140 | Inventory |
| [DatabaseConnectivityTests.java](../../backend/src/test/java/com/tayyar/DatabaseConnectivityTests.java) | 29 | Inventory |
| [AddressRulesTests.java](../../backend/src/test/java/com/tayyar/address/AddressRulesTests.java) | 62 | Inventory |
| [AddressesIT.java](../../backend/src/test/java/com/tayyar/address/AddressesIT.java) | 585 | Targeted |
| [AdminOperationsIT.java](../../backend/src/test/java/com/tayyar/admin/AdminOperationsIT.java) | 238 | Targeted |
| [IdentityIT.java](../../backend/src/test/java/com/tayyar/auth/IdentityIT.java) | 482 | Inventory |
| [IdentityRulesTests.java](../../backend/src/test/java/com/tayyar/auth/IdentityRulesTests.java) | 73 | Inventory |
| [BranchRulesTests.java](../../backend/src/test/java/com/tayyar/branch/BranchRulesTests.java) | 127 | Inventory |
| [BranchesIT.java](../../backend/src/test/java/com/tayyar/branch/BranchesIT.java) | 741 | Targeted |
| [CartIT.java](../../backend/src/test/java/com/tayyar/cart/CartIT.java) | 978 | Inventory |
| [CartRulesTests.java](../../backend/src/test/java/com/tayyar/cart/CartRulesTests.java) | 62 | Inventory |
| [CheckoutIT.java](../../backend/src/test/java/com/tayyar/cart/CheckoutIT.java) | 1176 | Targeted |
| [ApiExceptionHandlerTests.java](../../backend/src/test/java/com/tayyar/common/api/ApiExceptionHandlerTests.java) | 114 | Targeted |
| [DriverOperationsIT.java](../../backend/src/test/java/com/tayyar/delivery/dispatch/DriverOperationsIT.java) | 995 | Targeted |
| [DeliveryRulesTests.java](../../backend/src/test/java/com/tayyar/delivery/zone/DeliveryRulesTests.java) | 54 | Inventory |
| [DeliveryZonesIT.java](../../backend/src/test/java/com/tayyar/delivery/zone/DeliveryZonesIT.java) | 889 | Targeted |
| [DiscoveryIT.java](../../backend/src/test/java/com/tayyar/discovery/DiscoveryIT.java) | 678 | Inventory |
| [DiscoveryRulesTests.java](../../backend/src/test/java/com/tayyar/discovery/DiscoveryRulesTests.java) | 76 | Inventory |
| [HealthControllerTests.java](../../backend/src/test/java/com/tayyar/health/HealthControllerTests.java) | 28 | Inventory |
| [MenuIT.java](../../backend/src/test/java/com/tayyar/menu/MenuIT.java) | 858 | Inventory |
| [MenuRulesTests.java](../../backend/src/test/java/com/tayyar/menu/MenuRulesTests.java) | 39 | Inventory |
| [NotificationsIT.java](../../backend/src/test/java/com/tayyar/notification/NotificationsIT.java) | 196 | Inventory |
| [ObservabilityIT.java](../../backend/src/test/java/com/tayyar/operations/ObservabilityIT.java) | 110 | Inventory |
| [OperationsPropertiesTests.java](../../backend/src/test/java/com/tayyar/operations/OperationsPropertiesTests.java) | 50 | Inventory |
| [ReadinessFailureIT.java](../../backend/src/test/java/com/tayyar/operations/ReadinessFailureIT.java) | 42 | Inventory |
| [OrderOperationsIT.java](../../backend/src/test/java/com/tayyar/order/OrderOperationsIT.java) | 818 | Targeted |
| [OrderPaymentFoundationIT.java](../../backend/src/test/java/com/tayyar/order/OrderPaymentFoundationIT.java) | 702 | Inventory |
| [OrderRulesTests.java](../../backend/src/test/java/com/tayyar/order/OrderRulesTests.java) | 114 | Inventory |
| [PaymentRulesTests.java](../../backend/src/test/java/com/tayyar/payment/PaymentRulesTests.java) | 99 | Inventory |
| [PromotionRulesTests.java](../../backend/src/test/java/com/tayyar/promotion/PromotionRulesTests.java) | 47 | Inventory |
| [PromotionsIT.java](../../backend/src/test/java/com/tayyar/promotion/PromotionsIT.java) | 146 | Inventory |
| [RestaurantOperationsIT.java](../../backend/src/test/java/com/tayyar/restaurant/RestaurantOperationsIT.java) | 550 | Inventory |
| [RestaurantRulesTests.java](../../backend/src/test/java/com/tayyar/restaurant/RestaurantRulesTests.java) | 52 | Inventory |
| [RestaurantsIT.java](../../backend/src/test/java/com/tayyar/restaurant/RestaurantsIT.java) | 790 | Inventory |
| [ReviewsFavoritesIT.java](../../backend/src/test/java/com/tayyar/review/ReviewsFavoritesIT.java) | 225 | Inventory |
| [PostgresIntegrationTest.java](../../backend/src/test/java/com/tayyar/support/PostgresIntegrationTest.java) | 42 | Inventory |
| [WebSliceSecurity.java](../../backend/src/test/java/com/tayyar/support/WebSliceSecurity.java) | 13 | Inventory |
| [MigrationProbe.java](../../backend/src/test/java/com/tayyar/support/fixture/MigrationProbe.java) | 16 | Inventory |
| [V1000__create_foundation_probe.sql](../../backend/src/test/resources/db/foundation-test/V1000__create_foundation_probe.sql) | 6 | Inventory |

### Build, deployment, and profiles

| File | Lines | Review status |
|---|---:|---|
| [.dockerignore](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/backend/.dockerignore) | 28 | Companion |
| [.gitattributes](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/backend/.gitattributes) | 2 | Companion |
| [maven-wrapper.properties](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/backend/.mvn/wrapper/maven-wrapper.properties) | 4 | Companion |
| [Dockerfile](../../backend/Dockerfile) | 35 | Companion |
| [HealthProbe.java](../../backend/docker/HealthProbe.java) | 27 | Companion |
| [mvnw](../../backend/mvnw) | 295 | Companion |
| [mvnw.cmd](../../backend/mvnw.cmd) | 190 | Companion |
| [pom.xml](../../backend/pom.xml) | 115 | Targeted |
| [application-container-local.properties](../../backend/src/main/resources/application-container-local.properties) | 5 | Companion |
| [application-container-migrate.properties](../../backend/src/main/resources/application-container-migrate.properties) | 2 | Companion |
| [application-migrate.properties](../../backend/src/main/resources/application-migrate.properties) | 5 | Companion |
| [application-production.properties](../../backend/src/main/resources/application-production.properties) | 14 | Companion |
| [application.properties](../../backend/src/main/resources/application.properties) | 60 | Targeted |

### Flyway migrations

| File | Lines | Review status |
|---|---:|---|
| [V10__create_checkout_receipts.sql](../../backend/src/main/resources/db/migration/V10__create_checkout_receipts.sql) | 50 | Companion |
| [V11__create_driver_delivery_operations.sql](../../backend/src/main/resources/db/migration/V11__create_driver_delivery_operations.sql) | 98 | Companion |
| [V12__create_reviews_and_favorites.sql](../../backend/src/main/resources/db/migration/V12__create_reviews_and_favorites.sql) | 51 | Companion |
| [V13__create_promotions.sql](../../backend/src/main/resources/db/migration/V13__create_promotions.sql) | 113 | Targeted |
| [V14__create_notifications.sql](../../backend/src/main/resources/db/migration/V14__create_notifications.sql) | 48 | Companion |
| [V15__create_admin_operations.sql](../../backend/src/main/resources/db/migration/V15__create_admin_operations.sql) | 30 | Companion |
| [V16__support_restaurant_staff_memberships.sql](../../backend/src/main/resources/db/migration/V16__support_restaurant_staff_memberships.sql) | 6 | Targeted |
| [V17__support_failed_delivery_outcomes.sql](../../backend/src/main/resources/db/migration/V17__support_failed_delivery_outcomes.sql) | 69 | Targeted |
| [V18__notify_failed_delivery.sql](../../backend/src/main/resources/db/migration/V18__notify_failed_delivery.sql) | 5 | Targeted |
| [V19__record_checkout_quote_confirmation.sql](../../backend/src/main/resources/db/migration/V19__record_checkout_quote_confirmation.sql) | 2 | Targeted |
| [V1__create_users_and_roles.sql](../../backend/src/main/resources/db/migration/V1__create_users_and_roles.sql) | 44 | Companion |
| [V2__create_sessions_and_auth_rate_limits.sql](../../backend/src/main/resources/db/migration/V2__create_sessions_and_auth_rate_limits.sql) | 24 | Companion |
| [V3__create_restaurant_applications_and_memberships.sql](../../backend/src/main/resources/db/migration/V3__create_restaurant_applications_and_memberships.sql) | 122 | Targeted |
| [V4__create_branches.sql](../../backend/src/main/resources/db/migration/V4__create_branches.sql) | 67 | Targeted |
| [V5__create_restaurant_menus.sql](../../backend/src/main/resources/db/migration/V5__create_restaurant_menus.sql) | 71 | Companion |
| [V6__create_customer_addresses.sql](../../backend/src/main/resources/db/migration/V6__create_customer_addresses.sql) | 33 | Companion |
| [V7__create_delivery_zones.sql](../../backend/src/main/resources/db/migration/V7__create_delivery_zones.sql) | 62 | Companion |
| [V8__create_customer_carts.sql](../../backend/src/main/resources/db/migration/V8__create_customer_carts.sql) | 51 | Companion |
| [V9__create_orders_and_payments.sql](../../backend/src/main/resources/db/migration/V9__create_orders_and_payments.sql) | 165 | Companion |
