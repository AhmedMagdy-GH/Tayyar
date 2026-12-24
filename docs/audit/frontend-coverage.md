# Frontend file coverage

Scope is every tracked file under frontend at 691c399. Line counts include blank lines. A targeted review follows relevant control, state, layout, or contract paths. Inventory and scan record repository-wide coverage; those entries remain unverified at individual line and user-flow level. Test files use the same coverage labels for static assertion review. Browser and build execution evidence is in the primary audit.

| File | Lines | Depth |
| --- | ---: | --- |
| [frontend/.env.example](https://github.com/AhmedMagdy-GH/Tayyar/blob/main/frontend/.env.example) | 2 | Inventory and content scan |
| [frontend/.gitkeep](https://github.com/AhmedMagdy-GH/Tayyar/blob/691c39985d4a8aad597256092204764ac794e04a/frontend/.gitkeep) | 0 | Inventory and content scan |
| [frontend/README.md](../../frontend/README.md) | 67 | Targeted source review |
| [frontend/eslint.config.js](../../frontend/eslint.config.js) | 19 | Inventory and content scan |
| [frontend/index.html](../../frontend/index.html) | 14 | Targeted source review |
| [frontend/package-lock.json](https://github.com/AhmedMagdy-GH/Tayyar/blob/691c39985d4a8aad597256092204764ac794e04a/frontend/package-lock.json) | 5371 | Inventory and content scan |
| [frontend/package.json](../../frontend/package.json) | 46 | Targeted source review |
| [frontend/src/admin/AdminApp.test.tsx](../../frontend/src/admin/AdminApp.test.tsx) | 145 | Test cases sampled |
| [frontend/src/admin/AdminApp.tsx](../../frontend/src/admin/AdminApp.tsx) | 35 | Targeted source review |
| [frontend/src/admin/ApplicationsPages.tsx](../../frontend/src/admin/ApplicationsPages.tsx) | 27 | Inventory and dependency scan |
| [frontend/src/admin/AuditPage.tsx](../../frontend/src/admin/AuditPage.tsx) | 11 | Inventory and dependency scan |
| [frontend/src/admin/OrdersPages.tsx](../../frontend/src/admin/OrdersPages.tsx) | 22 | Targeted source review |
| [frontend/src/admin/OverviewPage.tsx](../../frontend/src/admin/OverviewPage.tsx) | 18 | Inventory and dependency scan |
| [frontend/src/admin/RestaurantsPages.tsx](../../frontend/src/admin/RestaurantsPages.tsx) | 24 | Targeted source review |
| [frontend/src/admin/UsersPages.tsx](../../frontend/src/admin/UsersPages.tsx) | 24 | Inventory and dependency scan |
| [frontend/src/admin/admin.css](../../frontend/src/admin/admin.css) | 23 | Targeted source review |
| [frontend/src/admin/drivers/DriverAssignmentForm.tsx](../../frontend/src/admin/drivers/DriverAssignmentForm.tsx) | 162 | Targeted source review |
| [frontend/src/admin/drivers/DriverDirectory.tsx](../../frontend/src/admin/drivers/DriverDirectory.tsx) | 55 | Inventory and dependency scan |
| [frontend/src/admin/drivers/DriverProvisionForm.tsx](../../frontend/src/admin/drivers/DriverProvisionForm.tsx) | 39 | Inventory and dependency scan |
| [frontend/src/admin/drivers/DriversPage.tsx](../../frontend/src/admin/drivers/DriversPage.tsx) | 17 | Inventory and dependency scan |
| [frontend/src/admin/drivers/api.ts](../../frontend/src/admin/drivers/api.ts) | 20 | Inventory and dependency scan |
| [frontend/src/admin/drivers/contracts.ts](../../frontend/src/admin/drivers/contracts.ts) | 33 | Inventory and dependency scan |
| [frontend/src/admin/drivers/queryKeys.ts](../../frontend/src/admin/drivers/queryKeys.ts) | 9 | Inventory and dependency scan |
| [frontend/src/admin/shared.tsx](../../frontend/src/admin/shared.tsx) | 34 | Targeted source review |
| [frontend/src/admin/table-responsive.css](../../frontend/src/admin/table-responsive.css) | 10 | Inventory and content scan |
| [frontend/src/api/addresses.ts](../../frontend/src/api/addresses.ts) | 11 | Targeted source review |
| [frontend/src/api/admin.ts](../../frontend/src/api/admin.ts) | 24 | Targeted source review |
| [frontend/src/api/auth.ts](../../frontend/src/api/auth.ts) | 24 | Inventory and dependency scan |
| [frontend/src/api/cart.ts](../../frontend/src/api/cart.ts) | 30 | Inventory and dependency scan |
| [frontend/src/api/checkout.ts](../../frontend/src/api/checkout.ts) | 15 | Targeted source review |
| [frontend/src/api/client.test.ts](../../frontend/src/api/client.test.ts) | 36 | Test cases sampled |
| [frontend/src/api/client.ts](../../frontend/src/api/client.ts) | 85 | Targeted source review |
| [frontend/src/api/contracts.ts](../../frontend/src/api/contracts.ts) | 436 | Targeted source review |
| [frontend/src/api/discovery.ts](../../frontend/src/api/discovery.ts) | 55 | Targeted source review |
| [frontend/src/api/driverOperations.ts](../../frontend/src/api/driverOperations.ts) | 20 | Targeted source review |
| [frontend/src/api/errors.ts](../../frontend/src/api/errors.ts) | 19 | Inventory and dependency scan |
| [frontend/src/api/favorites.ts](../../frontend/src/api/favorites.ts) | 14 | Targeted source review |
| [frontend/src/api/notifications.ts](../../frontend/src/api/notifications.ts) | 19 | Inventory and dependency scan |
| [frontend/src/api/orders.ts](../../frontend/src/api/orders.ts) | 18 | Targeted source review |
| [frontend/src/api/queryKeys.ts](../../frontend/src/api/queryKeys.ts) | 42 | Targeted source review |
| [frontend/src/api/restaurantOperations.ts](../../frontend/src/api/restaurantOperations.ts) | 55 | Targeted source review |
| [frontend/src/api/reviews.ts](../../frontend/src/api/reviews.ts) | 15 | Inventory and dependency scan |
| [frontend/src/api/sessionCache.test.ts](../../frontend/src/api/sessionCache.test.ts) | 57 | Inventory and content scan |
| [frontend/src/api/sessionCache.ts](../../frontend/src/api/sessionCache.ts) | 52 | Targeted source review |
| [frontend/src/app/App.test.tsx](../../frontend/src/app/App.test.tsx) | 56 | Inventory and content scan |
| [frontend/src/app/App.tsx](../../frontend/src/app/App.tsx) | 50 | Targeted source review |
| [frontend/src/app/SessionBoundary.test.tsx](../../frontend/src/app/SessionBoundary.test.tsx) | 22 | Inventory and content scan |
| [frontend/src/app/SessionBoundary.tsx](../../frontend/src/app/SessionBoundary.tsx) | 13 | Inventory and dependency scan |
| [frontend/src/components/AppHeader.test.tsx](../../frontend/src/components/AppHeader.test.tsx) | 35 | Inventory and content scan |
| [frontend/src/components/AppHeader.tsx](../../frontend/src/components/AppHeader.tsx) | 72 | Targeted source review |
| [frontend/src/components/BrandLogo.tsx](../../frontend/src/components/BrandLogo.tsx) | 13 | Inventory and dependency scan |
| [frontend/src/components/ConfirmDialog.tsx](../../frontend/src/components/ConfirmDialog.tsx) | 15 | Targeted source review |
| [frontend/src/components/FavoriteButton.test.tsx](../../frontend/src/components/FavoriteButton.test.tsx) | 52 | Inventory and content scan |
| [frontend/src/components/FavoriteButton.tsx](../../frontend/src/components/FavoriteButton.tsx) | 72 | Targeted source review |
| [frontend/src/components/FoodArt.tsx](../../frontend/src/components/FoodArt.tsx) | 16 | Inventory and dependency scan |
| [frontend/src/components/MobileNav.tsx](../../frontend/src/components/MobileNav.tsx) | 9 | Inventory and dependency scan |
| [frontend/src/components/OrderStatus.test.tsx](../../frontend/src/components/OrderStatus.test.tsx) | 16 | Test cases sampled |
| [frontend/src/components/OrderStatus.tsx](../../frontend/src/components/OrderStatus.tsx) | 22 | Targeted source review |
| [frontend/src/components/ProtectedRoute.tsx](../../frontend/src/components/ProtectedRoute.tsx) | 14 | Targeted source review |
| [frontend/src/components/RestaurantCard.tsx](../../frontend/src/components/RestaurantCard.tsx) | 37 | Targeted source review |
| [frontend/src/components/ReviewPanel.tsx](../../frontend/src/components/ReviewPanel.tsx) | 30 | Targeted source review |
| [frontend/src/components/States.tsx](../../frontend/src/components/States.tsx) | 17 | Inventory and dependency scan |
| [frontend/src/components/dialogKeyboard.ts](../../frontend/src/components/dialogKeyboard.ts) | 27 | Targeted source review |
| [frontend/src/demo/data.ts](../../frontend/src/demo/data.ts) | 69 | Inventory and dependency scan |
| [frontend/src/driver/DriverApp.test.tsx](../../frontend/src/driver/DriverApp.test.tsx) | 143 | Test cases sampled |
| [frontend/src/driver/DriverApp.tsx](../../frontend/src/driver/DriverApp.tsx) | 264 | Targeted source review |
| [frontend/src/driver/driver.css](../../frontend/src/driver/driver.css) | 141 | Inventory and content scan |
| [frontend/src/hooks/useCustomer.ts](../../frontend/src/hooks/useCustomer.ts) | 17 | Inventory and dependency scan |
| [frontend/src/main.tsx](../../frontend/src/main.tsx) | 24 | Targeted source review |
| [frontend/src/pages/AccountPage.test.tsx](../../frontend/src/pages/AccountPage.test.tsx) | 48 | Inventory and content scan |
| [frontend/src/pages/AccountPage.tsx](../../frontend/src/pages/AccountPage.tsx) | 41 | Targeted source review |
| [frontend/src/pages/AddressesPage.test.tsx](../../frontend/src/pages/AddressesPage.test.tsx) | 24 | Test cases sampled |
| [frontend/src/pages/AddressesPage.tsx](../../frontend/src/pages/AddressesPage.tsx) | 92 | Targeted source review |
| [frontend/src/pages/AuthPage.test.tsx](../../frontend/src/pages/AuthPage.test.tsx) | 43 | Inventory and content scan |
| [frontend/src/pages/AuthPage.tsx](../../frontend/src/pages/AuthPage.tsx) | 109 | Targeted source review |
| [frontend/src/pages/BrowseMenuCategory.tsx](../../frontend/src/pages/BrowseMenuCategory.tsx) | 65 | Targeted source review |
| [frontend/src/pages/CartPage.test.tsx](../../frontend/src/pages/CartPage.test.tsx) | 43 | Inventory and content scan |
| [frontend/src/pages/CartPage.tsx](../../frontend/src/pages/CartPage.tsx) | 47 | Targeted source review |
| [frontend/src/pages/CheckoutPage.test.tsx](../../frontend/src/pages/CheckoutPage.test.tsx) | 169 | Test cases sampled |
| [frontend/src/pages/CheckoutPage.tsx](../../frontend/src/pages/CheckoutPage.tsx) | 214 | Targeted source review |
| [frontend/src/pages/FavoritesPage.test.tsx](../../frontend/src/pages/FavoritesPage.test.tsx) | 38 | Inventory and content scan |
| [frontend/src/pages/FavoritesPage.tsx](../../frontend/src/pages/FavoritesPage.tsx) | 49 | Targeted source review |
| [frontend/src/pages/HomePage.test.tsx](../../frontend/src/pages/HomePage.test.tsx) | 32 | Inventory and content scan |
| [frontend/src/pages/HomePage.tsx](../../frontend/src/pages/HomePage.tsx) | 112 | Targeted source review |
| [frontend/src/pages/NotificationsPage.test.tsx](../../frontend/src/pages/NotificationsPage.test.tsx) | 34 | Inventory and content scan |
| [frontend/src/pages/NotificationsPage.tsx](../../frontend/src/pages/NotificationsPage.tsx) | 35 | Targeted source review |
| [frontend/src/pages/OrderConfirmationPage.test.tsx](../../frontend/src/pages/OrderConfirmationPage.test.tsx) | 24 | Inventory and content scan |
| [frontend/src/pages/OrderConfirmationPage.tsx](../../frontend/src/pages/OrderConfirmationPage.tsx) | 34 | Targeted source review |
| [frontend/src/pages/OrderDetailPage.test.tsx](../../frontend/src/pages/OrderDetailPage.test.tsx) | 50 | Inventory and content scan |
| [frontend/src/pages/OrderDetailPage.tsx](../../frontend/src/pages/OrderDetailPage.tsx) | 39 | Targeted source review |
| [frontend/src/pages/OrdersPage.test.tsx](../../frontend/src/pages/OrdersPage.test.tsx) | 30 | Inventory and content scan |
| [frontend/src/pages/OrdersPage.tsx](../../frontend/src/pages/OrdersPage.tsx) | 30 | Inventory and dependency scan |
| [frontend/src/pages/RestaurantPage.test.tsx](../../frontend/src/pages/RestaurantPage.test.tsx) | 83 | Inventory and content scan |
| [frontend/src/pages/RestaurantPage.tsx](../../frontend/src/pages/RestaurantPage.tsx) | 190 | Targeted source review |
| [frontend/src/pages/account.css](../../frontend/src/pages/account.css) | 54 | Inventory and content scan |
| [frontend/src/pages/cart-addresses-and-session.css](../../frontend/src/pages/cart-addresses-and-session.css) | 175 | Inventory and content scan |
| [frontend/src/pages/checkout.css](../../frontend/src/pages/checkout.css) | 110 | Targeted source review |
| [frontend/src/pages/checkoutAttempt.ts](../../frontend/src/pages/checkoutAttempt.ts) | 37 | Targeted source review |
| [frontend/src/pages/discovery-responsive.css](../../frontend/src/pages/discovery-responsive.css) | 114 | Inventory and content scan |
| [frontend/src/pages/discovery.css](../../frontend/src/pages/discovery.css) | 84 | Inventory and content scan |
| [frontend/src/pages/order-activity.css](../../frontend/src/pages/order-activity.css) | 30 | Inventory and content scan |
| [frontend/src/restaurant/BranchesPages.tsx](../../frontend/src/restaurant/BranchesPages.tsx) | 48 | Targeted source review |
| [frontend/src/restaurant/DeliveryPage.tsx](../../frontend/src/restaurant/DeliveryPage.tsx) | 41 | Targeted source review |
| [frontend/src/restaurant/HoursPage.test.tsx](../../frontend/src/restaurant/HoursPage.test.tsx) | 84 | Inventory and content scan |
| [frontend/src/restaurant/HoursPage.tsx](../../frontend/src/restaurant/HoursPage.tsx) | 120 | Targeted source review |
| [frontend/src/restaurant/OrdersPages.tsx](../../frontend/src/restaurant/OrdersPages.tsx) | 62 | Targeted source review |
| [frontend/src/restaurant/OverviewSettingsPages.tsx](../../frontend/src/restaurant/OverviewSettingsPages.tsx) | 50 | Inventory and dependency scan |
| [frontend/src/restaurant/RestaurantApp.tsx](../../frontend/src/restaurant/RestaurantApp.tsx) | 31 | Targeted source review |
| [frontend/src/restaurant/RestaurantApplicationPage.tsx](../../frontend/src/restaurant/RestaurantApplicationPage.tsx) | 23 | Inventory and dependency scan |
| [frontend/src/restaurant/RestaurantContext.tsx](../../frontend/src/restaurant/RestaurantContext.tsx) | 36 | Targeted source review |
| [frontend/src/restaurant/RestaurantOperations.test.tsx](../../frontend/src/restaurant/RestaurantOperations.test.tsx) | 265 | Inventory and content scan |
| [frontend/src/restaurant/RestaurantRoute.tsx](../../frontend/src/restaurant/RestaurantRoute.tsx) | 23 | Targeted source review |
| [frontend/src/restaurant/RestaurantShell.tsx](../../frontend/src/restaurant/RestaurantShell.tsx) | 30 | Inventory and dependency scan |
| [frontend/src/restaurant/StaffPage.tsx](../../frontend/src/restaurant/StaffPage.tsx) | 37 | Targeted source review |
| [frontend/src/restaurant/menu/BranchOverrides.tsx](../../frontend/src/restaurant/menu/BranchOverrides.tsx) | 124 | Targeted source review |
| [frontend/src/restaurant/menu/CategoryItems.tsx](../../frontend/src/restaurant/menu/CategoryItems.tsx) | 56 | Targeted source review |
| [frontend/src/restaurant/menu/MenuEditors.tsx](../../frontend/src/restaurant/menu/MenuEditors.tsx) | 151 | Targeted source review |
| [frontend/src/restaurant/menu/MenuPage.tsx](../../frontend/src/restaurant/menu/MenuPage.tsx) | 124 | Targeted source review |
| [frontend/src/restaurant/menu/MenuPager.tsx](../../frontend/src/restaurant/menu/MenuPager.tsx) | 13 | Inventory and dependency scan |
| [frontend/src/restaurant/menu/api.ts](../../frontend/src/restaurant/menu/api.ts) | 33 | Inventory and dependency scan |
| [frontend/src/restaurant/menu/contracts.ts](../../frontend/src/restaurant/menu/contracts.ts) | 25 | Inventory and dependency scan |
| [frontend/src/restaurant/menu/menu.css](../../frontend/src/restaurant/menu/menu.css) | 23 | Inventory and content scan |
| [frontend/src/restaurant/menu/queryKeys.ts](../../frontend/src/restaurant/menu/queryKeys.ts) | 19 | Inventory and dependency scan |
| [frontend/src/restaurant/operations.css](../../frontend/src/restaurant/operations.css) | 74 | Targeted source review |
| [frontend/src/restaurant/shared.tsx](../../frontend/src/restaurant/shared.tsx) | 26 | Inventory and dependency scan |
| [frontend/src/styles/foundation.css](../../frontend/src/styles/foundation.css) | 143 | Targeted source review |
| [frontend/src/styles/index.css](../../frontend/src/styles/index.css) | 14 | Inventory and content scan |
| [frontend/src/test/helpers.tsx](../../frontend/src/test/helpers.tsx) | 12 | Inventory and content scan |
| [frontend/src/test/setup.ts](../../frontend/src/test/setup.ts) | 5 | Inventory and content scan |
| [frontend/src/utils/money.ts](../../frontend/src/utils/money.ts) | 5 | Inventory and dependency scan |
| [frontend/src/utils/orderStatus.ts](../../frontend/src/utils/orderStatus.ts) | 11 | Targeted source review |
| [frontend/src/utils/pagination.ts](../../frontend/src/utils/pagination.ts) | 3 | Inventory and dependency scan |
| [frontend/src/vite-env.d.ts](../../frontend/src/vite-env.d.ts) | 1 | Inventory and content scan |
| [frontend/tsconfig.json](../../frontend/tsconfig.json) | 21 | Targeted source review |
| [frontend/vite.config.ts](../../frontend/vite.config.ts) | 21 | Targeted source review |
