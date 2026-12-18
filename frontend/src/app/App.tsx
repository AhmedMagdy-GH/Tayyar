import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { HomePage } from '../pages/HomePage'
import { RestaurantPage } from '../pages/RestaurantPage'
import { LoginPage, RegisterPage } from '../pages/AuthPage'
import { CartPage } from '../pages/CartPage'
import { ProtectedRoute } from '../components/ProtectedRoute'
import { AppErrorBoundary } from './AppErrorBoundary'
import { SessionBoundary } from './SessionBoundary'

const AdministratorMfaPage = lazy(() => import('../admin/auth/AdministratorMfaPage').then((module) => ({ default: module.AdministratorMfaPage })))
const StaffInvitationPage = lazy(() => import('../pages/StaffInvitationPage').then((module) => ({ default: module.StaffInvitationPage })))
const AddressesPage = lazy(() => import('../pages/AddressesPage').then((module) => ({ default: module.AddressesPage })))
const CheckoutPage = lazy(() => import('../pages/CheckoutPage').then((module) => ({ default: module.CheckoutPage })))
const OrderConfirmationPage = lazy(() => import('../pages/OrderConfirmationPage').then((module) => ({ default: module.OrderConfirmationPage })))
const OrdersPage = lazy(() => import('../pages/OrdersPage').then((module) => ({ default: module.OrdersPage })))
const OrderDetailPage = lazy(() => import('../pages/OrderDetailPage').then((module) => ({ default: module.OrderDetailPage })))
const NotificationsPage = lazy(() => import('../pages/NotificationsPage').then((module) => ({ default: module.NotificationsPage })))
const FavoritesPage = lazy(() => import('../pages/FavoritesPage').then((module) => ({ default: module.FavoritesPage })))
const AccountPage = lazy(() => import('../pages/AccountPage').then((module) => ({ default: module.AccountPage })))
const RestaurantApplicationPage = lazy(() => import('../restaurant/RestaurantApplicationPage').then((module) => ({ default: module.RestaurantApplicationPage })))
const DriverApp = lazy(() => import('../driver/DriverApp').then((module) => ({ default: module.DriverApp })))
const RestaurantApp = lazy(() => import('../restaurant/RestaurantApp').then((module) => ({ default: module.RestaurantApp })))
const AdminApp = lazy(() => import('../admin/AdminApp').then((module) => ({ default: module.AdminApp })))

function RouteLoading({ label }: { label: string }) {
  return <div className="session-loading" role="status" aria-live="polite"><span className="loader" /> {label}</div>
}

function WorkspaceRoute({ workspace, children }: { workspace: string; children: ReactNode }) {
  return (
    <AppErrorBoundary workspace={workspace}>
      <Suspense fallback={<RouteLoading label={`Loading ${workspace}…`} />}>{children}</Suspense>
    </AppErrorBoundary>
  )
}

export function App() {
  return (
    <SessionBoundary><Suspense fallback={<RouteLoading label="Loading page…" />}><Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/restaurants/:restaurantId" element={<RestaurantPage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/admin-auth" element={<AdministratorMfaPage />} />
      <Route path="/staff-invitation" element={<StaffInvitationPage />} />
      <Route path="/cart" element={<ProtectedRoute><CartPage /></ProtectedRoute>} />
      <Route path="/addresses" element={<ProtectedRoute><AddressesPage /></ProtectedRoute>} />
      <Route path="/checkout" element={<ProtectedRoute><CheckoutPage /></ProtectedRoute>} />
      <Route path="/orders/:orderId/confirmation" element={<ProtectedRoute><OrderConfirmationPage /></ProtectedRoute>} />
      <Route path="/orders" element={<ProtectedRoute><OrdersPage /></ProtectedRoute>} />
      <Route path="/orders/:orderId" element={<ProtectedRoute><OrderDetailPage /></ProtectedRoute>} />
      <Route path="/notifications" element={<ProtectedRoute><NotificationsPage /></ProtectedRoute>} />
      <Route path="/favorites" element={<ProtectedRoute><FavoritesPage /></ProtectedRoute>} />
      <Route path="/account" element={<ProtectedRoute><AccountPage /></ProtectedRoute>} />
      <Route path="/restaurant-application" element={<ProtectedRoute><RestaurantApplicationPage /></ProtectedRoute>} />
      <Route path="/restaurant/*" element={<WorkspaceRoute workspace="Restaurant operations"><RestaurantApp /></WorkspaceRoute>} />
      <Route path="/driver/*" element={<WorkspaceRoute workspace="Driver operations"><DriverApp /></WorkspaceRoute>} />
      <Route path="/admin/*" element={<WorkspaceRoute workspace="Admin operations"><AdminApp /></WorkspaceRoute>} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes></Suspense></SessionBoundary>
  )
}
