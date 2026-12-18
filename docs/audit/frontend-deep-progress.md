# Frontend full-content review log

Revision 691c399. Reviewed ranges below are inclusive. Lockfile excluded from this source-content pass and handled by dependency assessment. Generated and vendor files are outside scope.

### Admin routing, list and detail flows, and global options

- frontend/.env.example lines 1–2
- frontend/.gitkeep empty tracked placeholder
- frontend/README.md lines 1–67
- frontend/eslint.config.js lines 1–19
- frontend/index.html lines 1–14
- frontend/package.json lines 1–46
- frontend/src/admin/AdminApp.tsx lines 1–35
- frontend/src/admin/ApplicationsPages.tsx lines 1–27
- frontend/src/admin/AuditPage.tsx lines 1–11
- frontend/src/admin/OrdersPages.tsx lines 1–22
- frontend/src/admin/RestaurantsPages.tsx lines 1–24
- frontend/src/admin/UsersPages.tsx lines 1–24
- frontend/src/admin/admin.css lines 1–23

### Admin test cases, driver forms, and wire contracts

- frontend/src/admin/AdminApp.test.tsx lines 1–145
- frontend/src/admin/OverviewPage.tsx lines 1–18
- frontend/src/admin/drivers/DriverAssignmentForm.tsx lines 1–162
- frontend/src/admin/drivers/DriverDirectory.tsx lines 1–55
- frontend/src/admin/drivers/DriverProvisionForm.tsx lines 1–39
- frontend/src/admin/drivers/DriversPage.tsx lines 1–17
- frontend/src/admin/drivers/api.ts lines 1–20
- frontend/src/admin/drivers/contracts.ts lines 1–33
- frontend/src/admin/drivers/queryKeys.ts lines 1–9
- frontend/src/admin/shared.tsx lines 1–34
- frontend/src/admin/table-responsive.css lines 1–10
- frontend/src/api/addresses.ts lines 1–11
- frontend/src/api/admin.ts lines 1–24
- frontend/src/api/auth.ts lines 1–24
- frontend/src/api/cart.ts lines 1–30
- frontend/src/api/checkout.ts lines 1–15
- frontend/src/api/client.test.ts lines 1–36
- frontend/src/api/client.ts lines 1–85
- frontend/src/api/contracts.ts lines 1–436
- frontend/src/api/discovery.ts lines 1–55
- frontend/src/api/driverOperations.ts lines 1–20
- frontend/src/api/errors.ts lines 1–19
- frontend/src/api/favorites.ts lines 1–14
- frontend/src/api/notifications.ts lines 1–19
- frontend/src/api/orders.ts lines 1–18
- frontend/src/api/queryKeys.ts lines 1–42
- frontend/src/api/restaurantOperations.ts lines 1–55
- frontend/src/api/reviews.ts lines 1–15
- frontend/src/api/sessionCache.test.ts lines 1–57
- frontend/src/api/sessionCache.ts lines 1–52

### Session boundary, shared components, Driver workspace, and first customer page files

- frontend/src/app/App.test.tsx lines 1–56
- frontend/src/app/App.tsx lines 1–50
- frontend/src/app/SessionBoundary.test.tsx lines 1–22
- frontend/src/app/SessionBoundary.tsx lines 1–13
- frontend/src/components/AppHeader.test.tsx lines 1–35
- frontend/src/components/AppHeader.tsx lines 1–72
- frontend/src/components/BrandLogo.tsx lines 1–13
- frontend/src/components/ConfirmDialog.tsx lines 1–15
- frontend/src/components/FavoriteButton.test.tsx lines 1–52
- frontend/src/components/FavoriteButton.tsx lines 1–72
- frontend/src/components/FoodArt.tsx lines 1–16
- frontend/src/components/MobileNav.tsx lines 1–9
- frontend/src/components/OrderStatus.test.tsx lines 1–16
- frontend/src/components/OrderStatus.tsx lines 1–22
- frontend/src/components/ProtectedRoute.tsx lines 1–14
- frontend/src/components/RestaurantCard.tsx lines 1–37
- frontend/src/components/ReviewPanel.tsx lines 1–30
- frontend/src/components/States.tsx lines 1–17
- frontend/src/components/dialogKeyboard.ts lines 1–27
- frontend/src/demo/data.ts lines 1–69
- frontend/src/driver/DriverApp.test.tsx lines 1–143
- frontend/src/driver/DriverApp.tsx lines 1–264
- frontend/src/driver/driver.css lines 1–141
- frontend/src/hooks/useCustomer.ts lines 1–17
- frontend/src/main.tsx lines 1–24
- frontend/src/pages/AccountPage.test.tsx lines 1–48
- frontend/src/pages/AccountPage.tsx lines 1–41
- frontend/src/pages/AddressesPage.test.tsx lines 1–24

### Customer form, menu, checkout, and order source/test walkthroughs

- frontend/src/pages/AddressesPage.tsx lines 1–92
- frontend/src/pages/AuthPage.test.tsx lines 1–43
- frontend/src/pages/AuthPage.tsx lines 1–109
- frontend/src/pages/BrowseMenuCategory.tsx lines 1–65
- frontend/src/pages/CartPage.test.tsx lines 1–43
- frontend/src/pages/CartPage.tsx lines 1–47
- frontend/src/pages/CheckoutPage.test.tsx lines 1–169
- frontend/src/pages/CheckoutPage.tsx lines 1–214
- frontend/src/pages/FavoritesPage.test.tsx lines 1–38
- frontend/src/pages/FavoritesPage.tsx lines 1–49
- frontend/src/pages/HomePage.test.tsx lines 1–32
- frontend/src/pages/HomePage.tsx lines 1–112
- frontend/src/pages/NotificationsPage.test.tsx lines 1–34
- frontend/src/pages/NotificationsPage.tsx lines 1–35
- frontend/src/pages/OrderConfirmationPage.test.tsx lines 1–24
- frontend/src/pages/OrderConfirmationPage.tsx lines 1–34
- frontend/src/pages/OrderDetailPage.test.tsx lines 1–50
- frontend/src/pages/OrderDetailPage.tsx lines 1–39
- frontend/src/pages/OrdersPage.test.tsx lines 1–30
- frontend/src/pages/OrdersPage.tsx lines 1–30
- frontend/src/pages/RestaurantPage.test.tsx lines 1–83
- frontend/src/pages/RestaurantPage.tsx lines 1–190
- frontend/src/pages/account.css lines 1–54

### Storefront page styles and checkout attempt helper

- frontend/src/pages/cart-addresses-and-session.css lines 1–175
- frontend/src/pages/checkout.css lines 1–110
- frontend/src/pages/checkoutAttempt.ts lines 1–37
- frontend/src/pages/discovery-responsive.css lines 1–114
- frontend/src/pages/discovery.css lines 1–84

### Order activity styles and restaurant operations pages

- frontend/src/pages/order-activity.css lines 1–30
- frontend/src/restaurant/BranchesPages.tsx lines 1–48
- frontend/src/restaurant/DeliveryPage.tsx lines 1–41
- frontend/src/restaurant/HoursPage.test.tsx lines 1–84
- frontend/src/restaurant/HoursPage.tsx lines 1–120
- frontend/src/restaurant/OrdersPages.tsx lines 1–62
- frontend/src/restaurant/OverviewSettingsPages.tsx lines 1–50
- frontend/src/restaurant/RestaurantApp.tsx lines 1–31
- frontend/src/restaurant/RestaurantApplicationPage.tsx lines 1–23
- frontend/src/restaurant/RestaurantContext.tsx lines 1–36

### Restaurant operation integration tests, entry routes, shell and staff

- frontend/src/restaurant/RestaurantOperations.test.tsx lines 1–265
- frontend/src/restaurant/RestaurantRoute.tsx lines 1–23
- frontend/src/restaurant/RestaurantShell.tsx lines 1–30
- frontend/src/restaurant/StaffPage.tsx lines 1–37

### Restaurant menu operations, paging, versioned contracts and feature styles

- frontend/src/restaurant/menu/BranchOverrides.tsx lines 1–124
- frontend/src/restaurant/menu/CategoryItems.tsx lines 1–56
- frontend/src/restaurant/menu/MenuEditors.tsx lines 1–151
- frontend/src/restaurant/menu/MenuPage.tsx lines 1–124
- frontend/src/restaurant/menu/MenuPager.tsx lines 1–13
- frontend/src/restaurant/menu/api.ts lines 1–33
- frontend/src/restaurant/menu/contracts.ts lines 1–25
- frontend/src/restaurant/menu/menu.css lines 1–23
- frontend/src/restaurant/menu/queryKeys.ts lines 1–19

### Operations and foundation styles, test harness, utilities and build configuration

- frontend/src/restaurant/operations.css lines 1–74
- frontend/src/restaurant/shared.tsx lines 1–26
- frontend/src/styles/foundation.css lines 1–143
- frontend/src/styles/index.css lines 1–14
- frontend/src/test/helpers.tsx lines 1–12
- frontend/src/test/setup.ts lines 1–5
- frontend/src/utils/money.ts lines 1–5
- frontend/src/utils/orderStatus.ts lines 1–11
- frontend/src/utils/pagination.ts lines 1–3
- frontend/src/vite-env.d.ts lines 1–1
- frontend/tsconfig.json lines 1–21
- frontend/vite.config.ts lines 1–21
