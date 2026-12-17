import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { HomePage } from '../pages/HomePage'
import { RestaurantPage } from '../pages/RestaurantPage'
import { LoginPage, RegisterPage } from '../pages/AuthPage'
import { CartPage } from '../pages/CartPage'
import { StaffInvitationPage } from '../pages/StaffInvitationPage'
import { AddressesPage } from '../pages/AddressesPage'
import { ProtectedRoute } from '../components/ProtectedRoute'
import { CheckoutPage } from '../pages/CheckoutPage'
import { OrderConfirmationPage } from '../pages/OrderConfirmationPage'
import { OrdersPage } from '../pages/OrdersPage'
import { OrderDetailPage } from '../pages/OrderDetailPage'
import { NotificationsPage } from '../pages/NotificationsPage'
import { FavoritesPage } from '../pages/FavoritesPage'
import { AccountPage } from '../pages/AccountPage'
import { RestaurantApplicationPage } from '../restaurant/RestaurantApplicationPage'
import { AppErrorBoundary } from './AppErrorBoundary'
import { AdministratorMfaPage } from '../admin/auth/AdministratorMfaPage'
import { SessionBoundary } from './SessionBoundary'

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
    <SessionBoundary><Routes>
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
    </Routes></SessionBoundary>
  )
}
