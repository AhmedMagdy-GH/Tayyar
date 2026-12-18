# Backend Java full-content review log

Audit-only full-content pass at commit 691c399. Each completed batch lists every file read. This supplements the original checklist and does not replace runtime verification.


## ., health, operations, common/api, user

Completed 21 files and 740 physical lines. Traced startup, liveness, migration mode, operational configuration, CORS, body-size and correlation filters, MVC error handling, security-state projection, and role grant/revocation. Cross-checked public user projection against the JPA entity. Dispatched authorization error handling and checkout metric semantics were flagged for cross-package confirmation.

- [x] [BackendApplication.java](../../backend/src/main/java/com/tayyar/BackendApplication.java) · 13 lines
- [x] [common/api/ApiError.java](../../backend/src/main/java/com/tayyar/common/api/ApiError.java) · 9 lines
- [x] [common/api/ApiErrorController.java](../../backend/src/main/java/com/tayyar/common/api/ApiErrorController.java) · 30 lines
- [x] [common/api/ApiExceptionHandler.java](../../backend/src/main/java/com/tayyar/common/api/ApiExceptionHandler.java) · 77 lines
- [x] [common/api/RequestBodyTooLargeException.java](../../backend/src/main/java/com/tayyar/common/api/RequestBodyTooLargeException.java) · 9 lines
- [x] [common/api/RequestCorrelationFilter.java](../../backend/src/main/java/com/tayyar/common/api/RequestCorrelationFilter.java) · 54 lines
- [x] [common/api/RequestSizeLimitFilter.java](../../backend/src/main/java/com/tayyar/common/api/RequestSizeLimitFilter.java) · 113 lines
- [x] [health/HealthController.java](../../backend/src/main/java/com/tayyar/health/HealthController.java) · 13 lines
- [x] [health/HealthResponse.java](../../backend/src/main/java/com/tayyar/health/HealthResponse.java) · 4 lines
- [x] [operations/CheckoutMetrics.java](../../backend/src/main/java/com/tayyar/operations/CheckoutMetrics.java) · 26 lines
- [x] [operations/MigrationExitRunner.java](../../backend/src/main/java/com/tayyar/operations/MigrationExitRunner.java) · 24 lines
- [x] [operations/OperationsConfiguration.java](../../backend/src/main/java/com/tayyar/operations/OperationsConfiguration.java) · 71 lines
- [x] [operations/OperationsProperties.java](../../backend/src/main/java/com/tayyar/operations/OperationsProperties.java) · 43 lines
- [x] [user/AccountStatus.java](../../backend/src/main/java/com/tayyar/user/AccountStatus.java) · 7 lines
- [x] [user/CurrentUserController.java](../../backend/src/main/java/com/tayyar/user/CurrentUserController.java) · 25 lines
- [x] [user/RestaurantOwnerRoleService.java](../../backend/src/main/java/com/tayyar/user/RestaurantOwnerRoleService.java) · 35 lines
- [x] [user/RestaurantStaffRoleService.java](../../backend/src/main/java/com/tayyar/user/RestaurantStaffRoleService.java) · 35 lines
- [x] [user/Role.java](../../backend/src/main/java/com/tayyar/user/Role.java) · 9 lines
- [x] [user/User.java](../../backend/src/main/java/com/tayyar/user/User.java) · 98 lines
- [x] [user/UserRepository.java](../../backend/src/main/java/com/tayyar/user/UserRepository.java) · 22 lines
- [x] [user/UserResponse.java](../../backend/src/main/java/com/tayyar/user/UserResponse.java) · 23 lines


## auth

Completed 17 files and 764 physical lines. Traced request gates, registration, password validation, rate limits, CSRF, session persistence and invalidation, and security-specific API errors. IdentityExceptionHandler explicitly covers MVC method authorization failures, closing the earlier concern about a generic 500 response.

- [x] [auth/AuthController.java](../../backend/src/main/java/com/tayyar/auth/AuthController.java) · 60 lines
- [x] [auth/AuthRateLimiter.java](../../backend/src/main/java/com/tayyar/auth/AuthRateLimiter.java) · 64 lines
- [x] [auth/EmailAddress.java](../../backend/src/main/java/com/tayyar/auth/EmailAddress.java) · 11 lines
- [x] [auth/IdentityAuthenticationManager.java](../../backend/src/main/java/com/tayyar/auth/IdentityAuthenticationManager.java) · 52 lines
- [x] [auth/IdentityException.java](../../backend/src/main/java/com/tayyar/auth/IdentityException.java) · 22 lines
- [x] [auth/IdentityExceptionHandler.java](../../backend/src/main/java/com/tayyar/auth/IdentityExceptionHandler.java) · 49 lines
- [x] [auth/IdentityProperties.java](../../backend/src/main/java/com/tayyar/auth/IdentityProperties.java) · 24 lines
- [x] [auth/IdentitySecurityConfiguration.java](../../backend/src/main/java/com/tayyar/auth/IdentitySecurityConfiguration.java) · 200 lines
- [x] [auth/LoginRequest.java](../../backend/src/main/java/com/tayyar/auth/LoginRequest.java) · 15 lines
- [x] [auth/PasswordValidator.java](../../backend/src/main/java/com/tayyar/auth/PasswordValidator.java) · 14 lines
- [x] [auth/RegistrationRequest.java](../../backend/src/main/java/com/tayyar/auth/RegistrationRequest.java) · 21 lines
- [x] [auth/RegistrationService.java](../../backend/src/main/java/com/tayyar/auth/RegistrationService.java) · 52 lines
- [x] [auth/SecurityErrorWriter.java](../../backend/src/main/java/com/tayyar/auth/SecurityErrorWriter.java) · 44 lines
- [x] [auth/SessionLoginService.java](../../backend/src/main/java/com/tayyar/auth/SessionLoginService.java) · 38 lines
- [x] [auth/SessionPrincipal.java](../../backend/src/main/java/com/tayyar/auth/SessionPrincipal.java) · 20 lines
- [x] [auth/SessionValidityFilter.java](../../backend/src/main/java/com/tayyar/auth/SessionValidityFilter.java) · 61 lines
- [x] [auth/ValidPassword.java](../../backend/src/main/java/com/tayyar/auth/ValidPassword.java) · 17 lines


## review, favorite, notification

Completed 24 files and 868 physical lines. Confirmed discovery review routing and delivered-order ownership, retained moderation state on review edits, scoped recipient reads, deduplicated notifications, and idempotent favorite operations. Composite rating/list consistency remains covered by BE-04. Open question for the next pass is request-field presence among primitives in optimistic write contracts.

- [x] [favorite/FavoriteController.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteController.java) · 34 lines
- [x] [favorite/FavoriteDtos.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteDtos.java) · 10 lines
- [x] [favorite/FavoriteException.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteException.java) · 19 lines
- [x] [favorite/FavoriteExceptionHandler.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteExceptionHandler.java) · 21 lines
- [x] [favorite/FavoriteParameters.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteParameters.java) · 23 lines
- [x] [favorite/FavoriteService.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteService.java) · 22 lines
- [x] [favorite/FavoriteStore.java](../../backend/src/main/java/com/tayyar/favorite/FavoriteStore.java) · 45 lines
- [x] [notification/NotificationController.java](../../backend/src/main/java/com/tayyar/notification/NotificationController.java) · 54 lines
- [x] [notification/NotificationDtos.java](../../backend/src/main/java/com/tayyar/notification/NotificationDtos.java) · 36 lines
- [x] [notification/NotificationException.java](../../backend/src/main/java/com/tayyar/notification/NotificationException.java) · 26 lines
- [x] [notification/NotificationExceptionHandler.java](../../backend/src/main/java/com/tayyar/notification/NotificationExceptionHandler.java) · 22 lines
- [x] [notification/NotificationParameters.java](../../backend/src/main/java/com/tayyar/notification/NotificationParameters.java) · 42 lines
- [x] [notification/NotificationService.java](../../backend/src/main/java/com/tayyar/notification/NotificationService.java) · 96 lines
- [x] [notification/NotificationStore.java](../../backend/src/main/java/com/tayyar/notification/NotificationStore.java) · 100 lines
- [x] [notification/NotificationType.java](../../backend/src/main/java/com/tayyar/notification/NotificationType.java) · 14 lines
- [x] [notification/RelatedEntityType.java](../../backend/src/main/java/com/tayyar/notification/RelatedEntityType.java) · 7 lines
- [x] [review/ReviewController.java](../../backend/src/main/java/com/tayyar/review/ReviewController.java) · 40 lines
- [x] [review/ReviewDtos.java](../../backend/src/main/java/com/tayyar/review/ReviewDtos.java) · 34 lines
- [x] [review/ReviewException.java](../../backend/src/main/java/com/tayyar/review/ReviewException.java) · 33 lines
- [x] [review/ReviewExceptionHandler.java](../../backend/src/main/java/com/tayyar/review/ReviewExceptionHandler.java) · 21 lines
- [x] [review/ReviewParameters.java](../../backend/src/main/java/com/tayyar/review/ReviewParameters.java) · 25 lines
- [x] [review/ReviewService.java](../../backend/src/main/java/com/tayyar/review/ReviewService.java) · 45 lines
- [x] [review/ReviewStatus.java](../../backend/src/main/java/com/tayyar/review/ReviewStatus.java) · 3 lines
- [x] [review/ReviewStore.java](../../backend/src/main/java/com/tayyar/review/ReviewStore.java) · 96 lines


## address, admin

Completed 14 files and 1000 physical lines. Confirmed saved-address ownership, default clearing and versioned zone selection, admin filters and historical projections, and account lock guards. BE-02 remains valid after inspecting every admin DTO and route. Checked the legacy driver directory field against its documented compatibility purpose.

- [x] [address/AddressController.java](../../backend/src/main/java/com/tayyar/address/AddressController.java) · 78 lines
- [x] [address/AddressDtos.java](../../backend/src/main/java/com/tayyar/address/AddressDtos.java) · 54 lines
- [x] [address/AddressException.java](../../backend/src/main/java/com/tayyar/address/AddressException.java) · 28 lines
- [x] [address/AddressExceptionHandler.java](../../backend/src/main/java/com/tayyar/address/AddressExceptionHandler.java) · 31 lines
- [x] [address/AddressJournal.java](../../backend/src/main/java/com/tayyar/address/AddressJournal.java) · 31 lines
- [x] [address/AddressRepository.java](../../backend/src/main/java/com/tayyar/address/AddressRepository.java) · 24 lines
- [x] [address/AddressService.java](../../backend/src/main/java/com/tayyar/address/AddressService.java) · 119 lines
- [x] [address/CustomerAddress.java](../../backend/src/main/java/com/tayyar/address/CustomerAddress.java) · 149 lines
- [x] [admin/AdminController.java](../../backend/src/main/java/com/tayyar/admin/AdminController.java) · 82 lines
- [x] [admin/AdminDtos.java](../../backend/src/main/java/com/tayyar/admin/AdminDtos.java) · 79 lines
- [x] [admin/AdminException.java](../../backend/src/main/java/com/tayyar/admin/AdminException.java) · 27 lines
- [x] [admin/AdminExceptionHandler.java](../../backend/src/main/java/com/tayyar/admin/AdminExceptionHandler.java) · 25 lines
- [x] [admin/AdminQuery.java](../../backend/src/main/java/com/tayyar/admin/AdminQuery.java) · 162 lines
- [x] [admin/AdminService.java](../../backend/src/main/java/com/tayyar/admin/AdminService.java) · 111 lines


## checkout, payment

Completed 15 files and 943 physical lines. Read the full quote signature, receipt shape, activity lock, create/replay path, order-snapshot request, payment locking, provider fields, history, and transition rules. Replay returns the original purchase state by design. BE-03, BE-06, BE-07, and the cash disposition concern remain supported.

- [x] [checkout/CheckoutController.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutController.java) · 62 lines
- [x] [checkout/CheckoutDtos.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutDtos.java) · 41 lines
- [x] [checkout/CheckoutException.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutException.java) · 31 lines
- [x] [checkout/CheckoutExceptionHandler.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutExceptionHandler.java) · 42 lines
- [x] [checkout/CheckoutQuoteTerms.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutQuoteTerms.java) · 35 lines
- [x] [checkout/CheckoutService.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutService.java) · 255 lines
- [x] [checkout/CheckoutStore.java](../../backend/src/main/java/com/tayyar/checkout/CheckoutStore.java) · 91 lines
- [x] [payment/PaymentDtos.java](../../backend/src/main/java/com/tayyar/payment/PaymentDtos.java) · 36 lines
- [x] [payment/PaymentException.java](../../backend/src/main/java/com/tayyar/payment/PaymentException.java) · 28 lines
- [x] [payment/PaymentFulfillment.java](../../backend/src/main/java/com/tayyar/payment/PaymentFulfillment.java) · 16 lines
- [x] [payment/PaymentMethod.java](../../backend/src/main/java/com/tayyar/payment/PaymentMethod.java) · 6 lines
- [x] [payment/PaymentRules.java](../../backend/src/main/java/com/tayyar/payment/PaymentRules.java) · 44 lines
- [x] [payment/PaymentService.java](../../backend/src/main/java/com/tayyar/payment/PaymentService.java) · 92 lines
- [x] [payment/PaymentStatus.java](../../backend/src/main/java/com/tayyar/payment/PaymentStatus.java) · 10 lines
- [x] [payment/PaymentStore.java](../../backend/src/main/java/com/tayyar/payment/PaymentStore.java) · 154 lines


## cart

Completed 11 files and 956 physical lines. Read every request DTO, query parser, cart service, repository method, lock helper, and checkout participation path. Confirmed the acknowledgement price stays unchanged when a previously acknowledged line is incremented, so checkout still catches a stale price. Confirmed user and cart locks, retirement checks, and distinct 204 empty-cart contract.

- [x] [cart/CartCheckout.java](../../backend/src/main/java/com/tayyar/cart/CartCheckout.java) · 52 lines
- [x] [cart/CartController.java](../../backend/src/main/java/com/tayyar/cart/CartController.java) · 86 lines
- [x] [cart/CartDtos.java](../../backend/src/main/java/com/tayyar/cart/CartDtos.java) · 66 lines
- [x] [cart/CartException.java](../../backend/src/main/java/com/tayyar/cart/CartException.java) · 43 lines
- [x] [cart/CartExceptionHandler.java](../../backend/src/main/java/com/tayyar/cart/CartExceptionHandler.java) · 31 lines
- [x] [cart/CartParameters.java](../../backend/src/main/java/com/tayyar/cart/CartParameters.java) · 49 lines
- [x] [cart/CartQuery.java](../../backend/src/main/java/com/tayyar/cart/CartQuery.java) · 174 lines
- [x] [cart/CartRules.java](../../backend/src/main/java/com/tayyar/cart/CartRules.java) · 23 lines
- [x] [cart/CartService.java](../../backend/src/main/java/com/tayyar/cart/CartService.java) · 176 lines
- [x] [cart/CartStore.java](../../backend/src/main/java/com/tayyar/cart/CartStore.java) · 220 lines
- [x] [cart/CartValidationLocks.java](../../backend/src/main/java/com/tayyar/cart/CartValidationLocks.java) · 36 lines


## branch

Completed 13 files and 887 physical lines. Confirmed branch-scoped edit and staff locks, delivery-model guard, schedule replacement, same-day time semantics, and role/branch scope. The hours read combines version, weekly hours, and special hours across statements under default isolation, extending BE-04 to branch schedule editing.

- [x] [branch/Branch.java](../../backend/src/main/java/com/tayyar/branch/Branch.java) · 163 lines
- [x] [branch/BranchController.java](../../backend/src/main/java/com/tayyar/branch/BranchController.java) · 126 lines
- [x] [branch/BranchDtos.java](../../backend/src/main/java/com/tayyar/branch/BranchDtos.java) · 77 lines
- [x] [branch/BranchException.java](../../backend/src/main/java/com/tayyar/branch/BranchException.java) · 32 lines
- [x] [branch/BranchExceptionHandler.java](../../backend/src/main/java/com/tayyar/branch/BranchExceptionHandler.java) · 31 lines
- [x] [branch/BranchJournal.java](../../backend/src/main/java/com/tayyar/branch/BranchJournal.java) · 145 lines
- [x] [branch/BranchReadSql.java](../../backend/src/main/java/com/tayyar/branch/BranchReadSql.java) · 19 lines
- [x] [branch/BranchRepository.java](../../backend/src/main/java/com/tayyar/branch/BranchRepository.java) · 20 lines
- [x] [branch/BranchRules.java](../../backend/src/main/java/com/tayyar/branch/BranchRules.java) · 59 lines
- [x] [branch/BranchScheduleQuery.java](../../backend/src/main/java/com/tayyar/branch/BranchScheduleQuery.java) · 30 lines
- [x] [branch/BranchService.java](../../backend/src/main/java/com/tayyar/branch/BranchService.java) · 169 lines
- [x] [branch/BranchStatus.java](../../backend/src/main/java/com/tayyar/branch/BranchStatus.java) · 6 lines
- [x] [branch/DeliveryModel.java](../../backend/src/main/java/com/tayyar/branch/DeliveryModel.java) · 10 lines


## delivery/zone

Completed 16 files and 842 physical lines. Read both role-gated admin and geography endpoints, domain objects, validation, JPA repositories, transactional service, and checkout eligibility query. Confirmed the business distinction between geographic serviceability and checkout revalidation. Documented future-only batch primitive without reporting it as a current defect.

- [x] [delivery/zone/BranchDeliveryZone.java](../../backend/src/main/java/com/tayyar/delivery/zone/BranchDeliveryZone.java) · 64 lines
- [x] [delivery/zone/BranchDeliveryZoneRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/BranchDeliveryZoneRepository.java) · 18 lines
- [x] [delivery/zone/City.java](../../backend/src/main/java/com/tayyar/delivery/zone/City.java) · 33 lines
- [x] [delivery/zone/CityRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/CityRepository.java) · 13 lines
- [x] [delivery/zone/DeliveryController.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryController.java) · 125 lines
- [x] [delivery/zone/DeliveryDtos.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryDtos.java) · 81 lines
- [x] [delivery/zone/DeliveryException.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryException.java) · 29 lines
- [x] [delivery/zone/DeliveryExceptionHandler.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryExceptionHandler.java) · 31 lines
- [x] [delivery/zone/DeliveryReadSql.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryReadSql.java) · 19 lines
- [x] [delivery/zone/DeliveryRecord.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryRecord.java) · 31 lines
- [x] [delivery/zone/DeliveryRules.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryRules.java) · 38 lines
- [x] [delivery/zone/DeliveryService.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryService.java) · 166 lines
- [x] [delivery/zone/DeliveryZone.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryZone.java) · 38 lines
- [x] [delivery/zone/DeliveryZoneRepository.java](../../backend/src/main/java/com/tayyar/delivery/zone/DeliveryZoneRepository.java) · 16 lines
- [x] [delivery/zone/ServiceabilityQuery.java](../../backend/src/main/java/com/tayyar/delivery/zone/ServiceabilityQuery.java) · 109 lines
- [x] [delivery/zone/ServiceabilityService.java](../../backend/src/main/java/com/tayyar/delivery/zone/ServiceabilityService.java) · 31 lines


## promotion

Completed 9 files and 497 physical lines. Read all promotion contracts, normalization, type/range checks, tenant scope, window and usage eligibility, and transactional redemption writes. BE-07 separates confirmed lock behavior from unmeasured current capacity. Capturing time before a blocked lock could be evaluated with the same workload, with the intended purchase-time definition decided first.

- [x] [promotion/DiscountType.java](../../backend/src/main/java/com/tayyar/promotion/DiscountType.java) · 6 lines
- [x] [promotion/PromotionController.java](../../backend/src/main/java/com/tayyar/promotion/PromotionController.java) · 48 lines
- [x] [promotion/PromotionDtos.java](../../backend/src/main/java/com/tayyar/promotion/PromotionDtos.java) · 67 lines
- [x] [promotion/PromotionEvaluator.java](../../backend/src/main/java/com/tayyar/promotion/PromotionEvaluator.java) · 48 lines
- [x] [promotion/PromotionException.java](../../backend/src/main/java/com/tayyar/promotion/PromotionException.java) · 29 lines
- [x] [promotion/PromotionExceptionHandler.java](../../backend/src/main/java/com/tayyar/promotion/PromotionExceptionHandler.java) · 22 lines
- [x] [promotion/PromotionRules.java](../../backend/src/main/java/com/tayyar/promotion/PromotionRules.java) · 71 lines
- [x] [promotion/PromotionService.java](../../backend/src/main/java/com/tayyar/promotion/PromotionService.java) · 72 lines
- [x] [promotion/PromotionStore.java](../../backend/src/main/java/com/tayyar/promotion/PromotionStore.java) · 134 lines


## discovery

Completed 7 files and 764 physical lines. Read all public endpoint contracts, strict filters, saved-address ownership, joined visibility, shortlist counts, menu-version snapshot, and category/item batching. Checked shared SQL fragments and server-owned sort keys. Minimum card statistics describe independent branch minima by contract.

- [x] [discovery/DiscoveryController.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryController.java) · 68 lines
- [x] [discovery/DiscoveryDtos.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryDtos.java) · 107 lines
- [x] [discovery/DiscoveryException.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryException.java) · 24 lines
- [x] [discovery/DiscoveryExceptionHandler.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryExceptionHandler.java) · 31 lines
- [x] [discovery/DiscoveryParameters.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryParameters.java) · 101 lines
- [x] [discovery/DiscoveryQuery.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryQuery.java) · 372 lines
- [x] [discovery/DiscoveryService.java](../../backend/src/main/java/com/tayyar/discovery/DiscoveryService.java) · 61 lines


## menu

Completed 12 files and 1069 physical lines. Read all menu endpoints, JPA entities, shared projection fragments, bounded writes and lists, ordering, branch overrides, versioned operations, and purchase locks. Confirmed parent locking serializes active menu edits with purchase and confirmed separately issued management reads are susceptible to BE-04.

- [x] [menu/Menu.java](../../backend/src/main/java/com/tayyar/menu/Menu.java) · 65 lines
- [x] [menu/MenuCategory.java](../../backend/src/main/java/com/tayyar/menu/MenuCategory.java) · 40 lines
- [x] [menu/MenuController.java](../../backend/src/main/java/com/tayyar/menu/MenuController.java) · 185 lines
- [x] [menu/MenuDtos.java](../../backend/src/main/java/com/tayyar/menu/MenuDtos.java) · 112 lines
- [x] [menu/MenuException.java](../../backend/src/main/java/com/tayyar/menu/MenuException.java) · 28 lines
- [x] [menu/MenuExceptionHandler.java](../../backend/src/main/java/com/tayyar/menu/MenuExceptionHandler.java) · 31 lines
- [x] [menu/MenuItem.java](../../backend/src/main/java/com/tayyar/menu/MenuItem.java) · 47 lines
- [x] [menu/MenuJournal.java](../../backend/src/main/java/com/tayyar/menu/MenuJournal.java) · 344 lines
- [x] [menu/MenuReadSql.java](../../backend/src/main/java/com/tayyar/menu/MenuReadSql.java) · 10 lines
- [x] [menu/MenuRepository.java](../../backend/src/main/java/com/tayyar/menu/MenuRepository.java) · 16 lines
- [x] [menu/MenuRules.java](../../backend/src/main/java/com/tayyar/menu/MenuRules.java) · 14 lines
- [x] [menu/MenuService.java](../../backend/src/main/java/com/tayyar/menu/MenuService.java) · 177 lines


## delivery/dispatch

Completed 16 files and 1125 physical lines. Read all profile, assignment, pickup, delivery, and fail routes, validated request contracts, record locks, history projections, and payment coordination. Confirmed BE-05 and the pre-assignment guard in BE-01. Retained driver response-loss handling in the dedicated cross-layer frontend finding.

- [x] [delivery/dispatch/AdminDeliveryAssignmentController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AdminDeliveryAssignmentController.java) · 40 lines
- [x] [delivery/dispatch/AdminDriverController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AdminDriverController.java) · 27 lines
- [x] [delivery/dispatch/AssignmentStatus.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/AssignmentStatus.java) · 7 lines
- [x] [delivery/dispatch/DeliveryAssignmentService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DeliveryAssignmentService.java) · 57 lines
- [x] [delivery/dispatch/DeliveryRecoveryService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DeliveryRecoveryService.java) · 89 lines
- [x] [delivery/dispatch/DriverOperationsDtos.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsDtos.java) · 117 lines
- [x] [delivery/dispatch/DriverOperationsException.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsException.java) · 35 lines
- [x] [delivery/dispatch/DriverOperationsExceptionHandler.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsExceptionHandler.java) · 31 lines
- [x] [delivery/dispatch/DriverOperationsParameters.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsParameters.java) · 34 lines
- [x] [delivery/dispatch/DriverOperationsQuery.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsQuery.java) · 111 lines
- [x] [delivery/dispatch/DriverOperationsStore.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOperationsStore.java) · 249 lines
- [x] [delivery/dispatch/DriverOrderController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOrderController.java) · 53 lines
- [x] [delivery/dispatch/DriverOrderService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverOrderService.java) · 163 lines
- [x] [delivery/dispatch/DriverProfileController.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverProfileController.java) · 39 lines
- [x] [delivery/dispatch/DriverProfileService.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverProfileService.java) · 66 lines
- [x] [delivery/dispatch/DriverState.java](../../backend/src/main/java/com/tayyar/delivery/dispatch/DriverState.java) · 7 lines


## order

Completed 19 files and 1491 physical lines. Read all order transition, customer and restaurant routes, scope checks, financial calculation, snapshots, journals, and projections. Confirmed pre-assignment dead end and cash disposition gap. This pass identified BE-09, an accepted saved-address shape that quote accepts but order snapshot construction rejects.

- [x] [order/CustomerOrderController.java](../../backend/src/main/java/com/tayyar/order/CustomerOrderController.java) · 45 lines
- [x] [order/CustomerOrderOperationsService.java](../../backend/src/main/java/com/tayyar/order/CustomerOrderOperationsService.java) · 65 lines
- [x] [order/MoneyRules.java](../../backend/src/main/java/com/tayyar/order/MoneyRules.java) · 20 lines
- [x] [order/OrderDtos.java](../../backend/src/main/java/com/tayyar/order/OrderDtos.java) · 76 lines
- [x] [order/OrderException.java](../../backend/src/main/java/com/tayyar/order/OrderException.java) · 28 lines
- [x] [order/OrderFulfillment.java](../../backend/src/main/java/com/tayyar/order/OrderFulfillment.java) · 14 lines
- [x] [order/OrderOperationsAccess.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsAccess.java) · 114 lines
- [x] [order/OrderOperationsDtos.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsDtos.java) · 81 lines
- [x] [order/OrderOperationsException.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsException.java) · 35 lines
- [x] [order/OrderOperationsExceptionHandler.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsExceptionHandler.java) · 31 lines
- [x] [order/OrderOperationsParameters.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsParameters.java) · 72 lines
- [x] [order/OrderOperationsQuery.java](../../backend/src/main/java/com/tayyar/order/OrderOperationsQuery.java) · 198 lines
- [x] [order/OrderRules.java](../../backend/src/main/java/com/tayyar/order/OrderRules.java) · 53 lines
- [x] [order/OrderService.java](../../backend/src/main/java/com/tayyar/order/OrderService.java) · 179 lines
- [x] [order/OrderStatus.java](../../backend/src/main/java/com/tayyar/order/OrderStatus.java) · 22 lines
- [x] [order/OrderStore.java](../../backend/src/main/java/com/tayyar/order/OrderStore.java) · 251 lines
- [x] [order/RestaurantOrderController.java](../../backend/src/main/java/com/tayyar/order/RestaurantOrderController.java) · 76 lines
- [x] [order/RestaurantOrderOperationsService.java](../../backend/src/main/java/com/tayyar/order/RestaurantOrderOperationsService.java) · 101 lines
- [x] [order/TransitionActor.java](../../backend/src/main/java/com/tayyar/order/TransitionActor.java) · 30 lines


## restaurant, readmodel/restaurant

Completed 25 files and 1679 physical lines. Read application approval, ownership/role grant, owner/admin scope, staff assignment/removal, journal and snapshot reads, and the complete workspace context projection. Confirmed application approval persists role and membership within the review transaction. The workspace bootstrap and staff responses carry unbounded nested branch lists under legitimate growth, recorded as a capacity risk rather than a measured failure.

- [x] [readmodel/restaurant/JdbcRestaurantOperationsReadModel.java](../../backend/src/main/java/com/tayyar/readmodel/restaurant/JdbcRestaurantOperationsReadModel.java) · 120 lines
- [x] [restaurant/ApplicationController.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationController.java) · 72 lines
- [x] [restaurant/ApplicationRepository.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationRepository.java) · 13 lines
- [x] [restaurant/ApplicationService.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationService.java) · 142 lines
- [x] [restaurant/ApplicationStatus.java](../../backend/src/main/java/com/tayyar/restaurant/ApplicationStatus.java) · 7 lines
- [x] [restaurant/ManagedRestaurantAccess.java](../../backend/src/main/java/com/tayyar/restaurant/ManagedRestaurantAccess.java) · 10 lines
- [x] [restaurant/Restaurant.java](../../backend/src/main/java/com/tayyar/restaurant/Restaurant.java) · 91 lines
- [x] [restaurant/RestaurantAdminController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantAdminController.java) · 93 lines
- [x] [restaurant/RestaurantApplication.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantApplication.java) · 76 lines
- [x] [restaurant/RestaurantController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantController.java) · 53 lines
- [x] [restaurant/RestaurantDtos.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantDtos.java) · 102 lines
- [x] [restaurant/RestaurantException.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantException.java) · 34 lines
- [x] [restaurant/RestaurantExceptionHandler.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantExceptionHandler.java) · 31 lines
- [x] [restaurant/RestaurantJournal.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantJournal.java) · 298 lines
- [x] [restaurant/RestaurantOperationsController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsController.java) · 28 lines
- [x] [restaurant/RestaurantOperationsDtos.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsDtos.java) · 45 lines
- [x] [restaurant/RestaurantOperationsReadModel.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsReadModel.java) · 9 lines
- [x] [restaurant/RestaurantOperationsService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantOperationsService.java) · 26 lines
- [x] [restaurant/RestaurantRepository.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantRepository.java) · 13 lines
- [x] [restaurant/RestaurantService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantService.java) · 94 lines
- [x] [restaurant/RestaurantStaffController.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffController.java) · 64 lines
- [x] [restaurant/RestaurantStaffService.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffService.java) · 72 lines
- [x] [restaurant/RestaurantStaffStore.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStaffStore.java) · 174 lines
- [x] [restaurant/RestaurantStatus.java](../../backend/src/main/java/com/tayyar/restaurant/RestaurantStatus.java) · 6 lines
- [x] [restaurant/ReviewOutcome.java](../../backend/src/main/java/com/tayyar/restaurant/ReviewOutcome.java) · 6 lines


## Completion and cross-checks

All 219 tracked production Java files received a full-content read. The file list was checked against the tracked baseline. It contains 219 distinct paths with no omissions. Configuration, migrations, test execution, and the remaining application surfaces have separate coverage in the companion audit.

- Closed the suspected MVC access-denied mapping problem after reading IdentityExceptionHandler. It handles AccessDeniedException before the generic error mapper.
- Closed the suspected missing review version default. A standalone temporary Java program loaded the compiled ReviewDtos.Update type and the packaged Jackson 3.1.5 mapper libraries. The JSON object containing only a rating threw MismatchedInputException from absent-value handling. An initial JShell launch was blocked by Windows registry preferences, so the successful check used Java source-file execution with the same classpath and touched no application code.
- Confirmed the branch-hours variant of BE-04, saved-address compatibility defect BE-09, and nested read capacity risk BE-10. The first and third were source-traced. The saved-address defect was source-traced through the normal controller, quote, and commit paths and remains a candidate for local HTTP regression confirmation.
