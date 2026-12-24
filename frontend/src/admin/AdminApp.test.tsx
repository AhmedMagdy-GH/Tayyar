import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { vi } from 'vitest'
import { App } from '../app/App'
import { adminApi } from '../api/admin'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { ApiError } from '../api/client'
import { queryKeys } from '../api/queryKeys'
import { renderApp, testClient } from '../test/helpers'
import { driversApi } from './drivers/api'
import { DriverAssignmentForm } from './drivers/DriverAssignmentForm'

const now = '2026-09-13T10:00:00Z'
const admin = { id: '00000000-0000-4000-8000-000000000001', fullName: 'Admin User', email: 'admin@example.com', phone: null, status: 'ACTIVE', emailVerified: true, roles: ['ADMIN'] }
const user = { id: '00000000-0000-4000-8000-000000000002', fullName: 'Safe User', email: 'safe@example.com', status: 'ACTIVE' as const, roles: ['CUSTOMER'], createdAt: now, updatedAt: now }
const order = { id: '00000000-0000-4000-8000-000000000003', customerId: user.id, restaurantId: '00000000-0000-4000-8000-000000000004', restaurantName: 'Tayyar Grill', branchId: '00000000-0000-4000-8000-000000000005', branchName: 'Maadi', status: 'READY_FOR_PICKUP' as const, version: 7, finalTotal: 110, currency: 'EGP', payment: { method: 'CASH', status: 'PENDING', amount: 110, currency: 'EGP' }, assignment: null, createdAt: now }
const driver = { driverId: '00000000-0000-4000-8000-000000000006', accountStatus: 'ACTIVE' as const, state: 'AVAILABLE' as const, version: 2, activeAssignment: null, createdAt: now, updatedAt: now }
const application = { id: '00000000-0000-4000-8000-000000000007', applicantId: user.id, status: 'PENDING', revision: 1, version: 3, name: 'New Kitchen', description: 'Family meals', restaurantId: null, createdAt: now, updatedAt: now }
const restaurant = { id: '00000000-0000-4000-8000-000000000008', name: 'Tayyar Grill', description: 'Family grill', status: 'ACTIVE', version: 4, createdAt: now, updatedAt: now }
const restaurantDetail = { ...restaurant, branches: [{ id: order.branchId, name: 'Maadi', status: 'ACTIVE', paused: false, city: 'Cairo' }] }
const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, total: items.length })

beforeEach(() => {
  vi.spyOn(adminApi, 'users').mockResolvedValue(page([user])); vi.spyOn(adminApi, 'user').mockResolvedValue(user)
  vi.spyOn(adminApi, 'restaurants').mockResolvedValue(page([restaurant])); vi.spyOn(adminApi, 'restaurant').mockResolvedValue(restaurantDetail); vi.spyOn(adminApi, 'restaurantHistory').mockResolvedValue(page([])); vi.spyOn(adminApi, 'applications').mockResolvedValue(page([application])); vi.spyOn(adminApi, 'orders').mockResolvedValue(page([order])); vi.spyOn(driversApi, 'list').mockResolvedValue(page([driver])); vi.spyOn(adminApi, 'audit').mockResolvedValue(page([]))
  vi.spyOn(adminApi, 'application').mockResolvedValue(application); vi.spyOn(adminApi, 'applicationSubmissions').mockResolvedValue(page([])); vi.spyOn(adminApi, 'applicationDecisions').mockResolvedValue(page([]))
  vi.spyOn(adminApi, 'order').mockResolvedValue({ order, items: [{ name: 'Kofta', unitPrice: 100, quantity: 1, lineSubtotal: 100 }], deliveryAddress: { label: 'Home', street: 'Street', building: '10', floor: null, apartment: null, landmark: null, instructions: null, city: 'Cairo', region: null, postalCode: null, countryCode: 'EG' }, history: [] })
  vi.spyOn(adminApi, 'branch').mockResolvedValue({ id: order.branchId, restaurantId: order.restaurantId, profile: { name: 'Maadi', addressLine1: 'Street', addressLine2: null, city: 'Cairo', region: null, postalCode: null, countryCode: 'EG', phone: null, latitude: null, longitude: null, timezone: 'Africa/Cairo', deliveryModel: 'TAYYAR_DELIVERY' }, status: 'ACTIVE', paused: false, version: 1, createdAt: now, updatedAt: now })
})
afterEach(() => vi.restoreAllMocks())

function client(roles = ['ADMIN']) { const value = testClient(); value.setQueryData(queryKeys.currentUser, { ...admin, roles }); return value }

it('permits Admin and denies every other account family', async () => {
  // Load the workspace before starting the role assertions in a cold test worker.
  await import('./AdminApp')
  await act(async () => { renderApp(<App />, client(), ['/admin']) })
  expect(await screen.findByRole('heading', { name: 'Admin overview' })).toBeInTheDocument()
  for (const roles of [['CUSTOMER'], ['RESTAURANT_OWNER'], ['RESTAURANT_STAFF'], ['DRIVER']]) { const view = renderApp(<App />, client(roles), ['/admin']); expect(await screen.findByRole('heading', { name: /Your favorites/i })).toBeInTheDocument(); view.unmount() }
  const anonymous = testClient(); anonymous.setQueryData(queryKeys.currentUser, null); renderApp(<App />, anonymous, ['/admin']); expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
})

it('uses paginated server filters and opens safe user detail', async () => {
  renderApp(<App />, client(), ['/admin/users']); expect(await screen.findByText('safe@example.com')).toBeInTheDocument(); fireEvent.change(screen.getByLabelText('Email'), { target: { value: ' SAFE@EXAMPLE.COM ' } }); fireEvent.click(screen.getByRole('button', { name: 'Search users' })); await waitFor(() => expect(adminApi.users).toHaveBeenLastCalledWith(expect.objectContaining({ email: 'safe@example.com', page: 0 })))
})

it('confirms suspension and refetches authoritative detail after a 409', async () => {
  vi.spyOn(adminApi, 'accountStatus').mockRejectedValue(new ApiError('Customer has a live Order', 409)); renderApp(<App />, client(), [`/admin/users/${user.id}`]); fireEvent.click(await screen.findByRole('button', { name: 'Suspend account' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Support review' } }); fireEvent.click(screen.getAllByRole('button', { name: 'Suspend account' }).at(-1)!); expect(await screen.findByText('Customer has a live Order')).toBeInTheDocument(); expect(adminApi.user).toHaveBeenCalled()
})

it('suspends and reactivates only after authoritative server responses', async () => {
  const status = vi.spyOn(adminApi, 'accountStatus').mockResolvedValueOnce({ ...user, status: 'SUSPENDED' }).mockResolvedValueOnce(user); renderApp(<App />, client(), [`/admin/users/${user.id}`]); fireEvent.click(await screen.findByRole('button', { name: 'Suspend account' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Verified support action' } }); fireEvent.click(screen.getAllByRole('button', { name: 'Suspend account' }).at(-1)!); expect(await screen.findByText(/suspended after server confirmation/i)).toBeInTheDocument(); fireEvent.click(screen.getByRole('button', { name: 'Reactivate account' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Review complete' } }); fireEvent.click(screen.getAllByRole('button', { name: 'Reactivate account' }).at(-1)!); await waitFor(() => expect(status).toHaveBeenLastCalledWith(user.id, 'reactivation', 'Review complete'))
})

it('lists Restaurant branches and submits versioned suspend/reactivate changes', async () => {
  const suspendedRestaurant = { ...restaurantDetail, status: 'SUSPENDED', version: 5 }; vi.mocked(adminApi.restaurant).mockResolvedValueOnce(restaurantDetail).mockResolvedValueOnce(suspendedRestaurant).mockResolvedValueOnce(restaurantDetail); const status = vi.spyOn(adminApi, 'restaurantStatus').mockResolvedValueOnce(suspendedRestaurant).mockResolvedValueOnce(restaurant); renderApp(<App />, client(), [`/admin/restaurants/${restaurant.id}`]); expect(await screen.findByText('Maadi')).toBeInTheDocument(); fireEvent.click(screen.getByRole('button', { name: 'Suspend restaurant' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Operational review' } }); fireEvent.click(screen.getAllByRole('button', { name: 'Suspend restaurant' }).at(-1)!); await waitFor(() => expect(status).toHaveBeenCalledWith(restaurant.id, 'SUSPENDED', 4, 'Operational review')); fireEvent.click(await screen.findByRole('button', { name: 'Reactivate restaurant' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Review complete' } }); fireEvent.click(screen.getAllByRole('button', { name: 'Reactivate restaurant' }).at(-1)!); await waitFor(() => expect(status).toHaveBeenLastCalledWith(restaurant.id, 'ACTIVE', 5, 'Review complete'))
})

it('paginates a large restaurant without hiding its overview or status actions', async () => {
  vi.mocked(adminApi.restaurant).mockResolvedValue({ ...restaurantDetail, branchesTruncated: true })
  const template = await adminApi.branch(restaurant.id, order.branchId)
  const branchPage = vi.spyOn(restaurantOperationsApi, 'branches')
    .mockResolvedValueOnce({ items: [template], page: 0, size: 20, total: 101 })
    .mockResolvedValueOnce({
      items: [{ ...template, id: 'next-branch', profile: { ...template.profile, name: 'Second page branch' } }],
      page: 1, size: 20, total: 101,
    })
  renderApp(<App />, client(), [`/admin/restaurants/${restaurant.id}`])
  expect(await screen.findByRole('heading', { name: 'Maadi' })).toBeInTheDocument()
  fireEvent.click(screen.getAllByRole('button', { name: 'Next' }).find((button) => !button.hasAttribute('disabled'))!)
  expect(await screen.findByRole('heading', { name: 'Second page branch' })).toBeInTheDocument()
  expect(branchPage).toHaveBeenLastCalledWith(restaurant.id, 1, 20)
  expect(screen.getByRole('button', { name: 'Suspend restaurant' })).toBeEnabled()
})

it('submits a versioned application rejection with its required reason', async () => {
  vi.spyOn(adminApi, 'decideApplication').mockResolvedValue({ ...application, status: 'REJECTED' }); renderApp(<App />, client(), [`/admin/applications/${application.id}`]); fireEvent.click(await screen.findByRole('button', { name: 'Reject' })); fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'Incomplete documents' } }); fireEvent.click(screen.getByRole('button', { name: 'Reject application' })); await waitFor(() => expect(adminApi.decideApplication).toHaveBeenCalledWith(application.id, 'REJECTED', 3, 'Incomplete documents'))
})

it('records a versioned application approval after server confirmation', async () => {
  vi.spyOn(adminApi, 'decideApplication').mockResolvedValue({ ...application, status: 'APPROVED' }); renderApp(<App />, client(), [`/admin/applications/${application.id}`]); fireEvent.click(await screen.findByRole('button', { name: 'Approve' })); fireEvent.click(screen.getByRole('button', { name: 'Approve application' })); await waitFor(() => expect(adminApi.decideApplication).toHaveBeenCalledWith(application.id, 'APPROVED', 3, '')); expect(await screen.findByText(/decision recorded after server confirmation/i)).toBeInTheDocument()
})

it('approves without inventing a reason and refetches after stale application conflict', async () => {
  const decide = vi.spyOn(adminApi, 'decideApplication').mockRejectedValue(new ApiError('Application was already reviewed', 409)); renderApp(<App />, client(), [`/admin/applications/${application.id}`]); fireEvent.click(await screen.findByRole('button', { name: 'Approve' })); fireEvent.click(screen.getByRole('button', { name: 'Approve application' })); expect(await screen.findByText('Application was already reviewed')).toBeInTheDocument(); expect(decide).toHaveBeenCalledWith(application.id, 'APPROVED', 3, ''); expect(adminApi.application).toHaveBeenCalled()
})

it('applies bounded Order filters through the server query', async () => {
  renderApp(<App />, client(), ['/admin/orders']); await screen.findByText('Tayyar Grill'); fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'READY_FOR_PICKUP' } }); fireEvent.change(screen.getByLabelText('Restaurant ID'), { target: { value: restaurant.id } }); fireEvent.click(screen.getByRole('button', { name: 'Search orders' })); await waitFor(() => expect(adminApi.orders).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'READY_FOR_PICKUP', restaurantId: restaurant.id, page: 0 })))
})

it('renders the authoritative version without offering recovery for an unassigned order', async () => {
  renderApp(<App />, client(), [`/admin/orders/${order.id}`]); expect(await screen.findByText('Kofta')).toBeInTheDocument(); expect(screen.getByText('7')).toBeInTheDocument(); expect(screen.queryByRole('button', { name: /cancel|refund|paid|force/i })).not.toBeInTheDocument(); expect(screen.queryByRole('button', { name: 'Report failed delivery' })).not.toBeInTheDocument()
})

const activeAssignment = { assignmentId: 'a-recovery', driverId: driver.driverId, status: 'ACTIVE', version: 4, assignedAt: now }
const activeRecovery = { order: { ...order, assignment: activeAssignment }, items: [], deliveryAddress: null, history: [] }
const failedRecovery = {
  ...activeRecovery,
  order: {
    ...activeRecovery.order, version: 8, status: 'DELIVERY_FAILED' as const,
    assignment: { ...activeAssignment, version: 5, status: 'FAILED' },
    payment: { ...order.payment, status: 'VOIDED' },
  },
}

async function confirmFailedDelivery() {
  fireEvent.click(await screen.findByRole('button', { name: 'Report failed delivery' }))
  const dialog = within(screen.getByRole('alertdialog'))
  const submit = dialog.getByRole('button', { name: 'Mark delivery failed' })
  expect(submit).toBeDisabled()
  fireEvent.change(dialog.getByLabelText('Reason'), { target: { value: 'Customer unavailable' } })
  expect(submit).toBeDisabled()
  fireEvent.click(dialog.getByRole('checkbox', { name: /collected no cash/i }))
  fireEvent.click(submit)
}

it('reports an assigned failure only after no-cash confirmation and refreshes the order', async () => {
  vi.mocked(adminApi.order).mockResolvedValueOnce(activeRecovery).mockResolvedValue(failedRecovery)
  const fail = vi.spyOn(driversApi, 'reportFailure').mockResolvedValue({
    orderId: order.id, orderVersion: 8, orderStatus: 'DELIVERY_FAILED', assignmentId: activeAssignment.assignmentId,
    assignmentStatus: 'FAILED', assignmentVersion: 5, paymentStatus: 'VOIDED',
  })
  renderApp(<App />, client(), ['/admin/orders/' + order.id])
  await confirmFailedDelivery()
  expect(await screen.findByText('Delivery marked failed and uncollected cash voided.')).toBeInTheDocument()
  expect(fail).toHaveBeenCalledExactlyOnceWith(order.id, {
    orderVersion: 7, assignmentVersion: 4, reason: 'Customer unavailable', noCashCollected: true,
  })
  expect(await screen.findByText('DELIVERY FAILED')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Report failed delivery' })).not.toBeInTheDocument()
})

it('reconciles a committed failure when its response is lost', async () => {
  vi.mocked(adminApi.order).mockResolvedValueOnce(activeRecovery).mockResolvedValue(failedRecovery)
  const fail = vi.spyOn(driversApi, 'reportFailure').mockRejectedValue(new TypeError('Connection lost'))
  renderApp(<App />, client(), ['/admin/orders/' + order.id])
  await confirmFailedDelivery()
  expect(await screen.findByText('The latest order shows delivery failed and uncollected cash voided.')).toBeInTheDocument()
  expect(fail).toHaveBeenCalledTimes(1)
})

it('requires an explicit refresh before retrying when the order cannot be reconciled', async () => {
  vi.mocked(adminApi.order).mockResolvedValueOnce(activeRecovery).mockRejectedValueOnce(new TypeError('Connection lost'))
    .mockResolvedValue(activeRecovery)
  const fail = vi.spyOn(driversApi, 'reportFailure').mockRejectedValue(new ApiError('Order changed; reload and retry', 409))
  renderApp(<App />, client(), ['/admin/orders/' + order.id])
  await confirmFailedDelivery()
  expect(await screen.findByText('Order changed; reload and retry')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Report failed delivery' })).not.toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Reload order before retrying' }))
  expect(await screen.findByRole('button', { name: 'Report failed delivery' })).toBeEnabled()
  expect(fail).toHaveBeenCalledTimes(1)
})

it('assigns an available Driver using the selected Admin Order version', async () => {
  vi.spyOn(driversApi, 'assign').mockResolvedValue({ assignmentId: 'a1', orderId: order.id, driverId: driver.driverId, status: 'ACTIVE', version: 0, assignedAt: now, completedAt: null }); renderApp(<App />, client(), ['/admin/drivers']); await screen.findByRole('option', { name: /Tayyar Grill/ }); fireEvent.change(screen.getByLabelText('Order'), { target: { value: order.id } }); expect(await screen.findByText('Platform delivery confirmed.')).toBeInTheDocument(); fireEvent.change(screen.getByLabelText('Available Driver'), { target: { value: driver.driverId } }); fireEvent.click(screen.getByRole('button', { name: 'Assign Driver' })); await waitFor(() => expect(driversApi.assign).toHaveBeenCalledWith({ orderId: order.id, driverId: driver.driverId, orderVersion: 7 }))
})

it('provisions an eligible Driver and refetches without optimistic state', async () => {
  vi.spyOn(driversApi, 'provision').mockResolvedValue({ driverId: driver.driverId, state: 'OFFLINE', version: 0, updatedAt: now }); renderApp(<App />, client(), ['/admin/drivers']); await screen.findByText(/Provision Driver/); fireEvent.change(screen.getByLabelText('User ID'), { target: { value: driver.driverId } }); fireEvent.click(screen.getByRole('button', { name: 'Provision profile' })); expect(await screen.findByText(/provisioned after server confirmation/i)).toBeInTheDocument(); expect(driversApi.provision).toHaveBeenCalledWith({ userId: driver.driverId })
})

it('shows a stale assignment conflict, refetches scoped state, and never retries', async () => {
  const assign = vi.spyOn(driversApi, 'assign').mockRejectedValue(new ApiError('Order version is stale', 409)); renderApp(<App />, client(), ['/admin/drivers']); await screen.findByRole('option', { name: /Tayyar Grill/ }); fireEvent.change(screen.getByLabelText('Order'), { target: { value: order.id } }); await screen.findByText('Platform delivery confirmed.'); fireEvent.change(screen.getByLabelText('Available Driver'), { target: { value: driver.driverId } }); fireEvent.click(screen.getByRole('button', { name: 'Assign Driver' })); expect(await screen.findByText('Order version is stale')).toBeInTheDocument(); expect(assign).toHaveBeenCalledTimes(1); expect(adminApi.orders).toHaveBeenCalled()
})

it('keeps the assignment conflict visible when the detail refresh fails', async () => {
  const assign = vi.spyOn(driversApi, 'assign').mockRejectedValue(new ApiError('Order version is stale', 409))
  vi.mocked(adminApi.order).mockRejectedValueOnce(new TypeError('Network unavailable'))
  renderApp(<DriverAssignmentForm />, client())

  await screen.findByRole('option', { name: /Tayyar Grill/ })
  fireEvent.change(screen.getByLabelText('Order'), { target: { value: order.id } })
  await screen.findByText('Platform delivery confirmed.')
  fireEvent.change(screen.getByLabelText('Available Driver'), { target: { value: driver.driverId } })
  fireEvent.click(screen.getByRole('button', { name: 'Assign Driver' }))

  expect(await screen.findByText('Assignment choices could not be refreshed.')).toBeInTheDocument()
  expect(screen.getByText('Order version is stale')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Assign Driver' })).toBeDisabled()
  expect(screen.getByLabelText('Order')).toHaveValue('')
  fireEvent.click(screen.getByRole('button', { name: 'Reload assignment choices' }))
  await waitFor(() => expect(screen.getByLabelText('Order')).toBeEnabled())
  expect(assign).toHaveBeenCalledTimes(1)
})

it('links to the assigned order from the driver directory', async () => {
  vi.mocked(driversApi.list).mockResolvedValue(page([{
    ...driver, state: 'BUSY', activeAssignment: { assignmentId: 'a-existing', orderId: order.id, status: 'ACTIVE', assignedAt: now },
  }]))
  renderApp(<App />, client(), ['/admin/drivers'])
  const activeOrder = await screen.findByRole('link', { name: /Active order/ })
  expect(activeOrder).toHaveAttribute('href', `/admin/orders/${order.id}`)
})

it('pages assignment choices beyond the initial server page and excludes assigned Orders', async () => {
  const laterOrder = { ...order, id: '00000000-0000-4000-8000-000000000099', version: 11 }
  const assignedOrder = { ...order, id: '00000000-0000-4000-8000-000000000098', assignment: { assignmentId: 'a-existing', driverId: driver.driverId, status: 'ACTIVE', assignedAt: now } }
  vi.mocked(adminApi.orders).mockImplementation(async (filters) => filters.page === 1 ? { items: [laterOrder, assignedOrder], page: 1, size: 20, total: 21 } : { items: [order], page: 0, size: 20, total: 21 })
  renderApp(<App />, client(), ['/admin/drivers'])
  const next = await screen.findByRole('button', { name: 'Next eligible Orders' }); await waitFor(() => expect(next).not.toBeDisabled()); fireEvent.click(next)
  const option = await screen.findByRole('option', { name: /v11/ })
  expect(option).toBeInTheDocument()
  expect(screen.queryByRole('option', { name: /00000000.*v7/ })).not.toBeInTheDocument()
  expect(adminApi.orders).toHaveBeenCalledWith(expect.objectContaining({ page: 1, size: 20 }))
})

it('keeps mobile Admin Sign out reachable', async () => {
  renderApp(<App />, client(), ['/admin'])
  expect(await screen.findByRole('button', { name: 'Sign out of Admin' })).toBeInTheDocument()
})

it('restores focus to the dialog trigger after cancellation', async () => {
  renderApp(<App />, client(), [`/admin/users/${user.id}`])
  const trigger = await screen.findByRole('button', { name: 'Suspend account' }); trigger.focus(); fireEvent.click(trigger)
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))
  await waitFor(() => expect(trigger).toHaveFocus())
})

it('renders audit fields structurally and applies server filters', async () => {
  vi.mocked(adminApi.audit).mockResolvedValue(page([{ id: 'a1', actorId: admin.id, actionType: 'ACCOUNT_SUSPENDED', targetEntityType: 'USER', targetEntityId: user.id, reason: 'Verified abuse', beforeState: 'ACTIVE', afterState: 'SUSPENDED', occurredAt: now }])); renderApp(<App />, client(), ['/admin/audit']); expect(await screen.findByText('Verified abuse')).toBeInTheDocument(); fireEvent.change(screen.getByLabelText('Action'), { target: { value: 'ACCOUNT_SUSPENDED' } }); fireEvent.click(screen.getByRole('button', { name: 'Filter audit' })); await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith(expect.objectContaining({ action: 'ACCOUNT_SUSPENDED' })))
})

it('paginates the immutable audit viewer through the server', async () => {
  vi.mocked(adminApi.audit).mockResolvedValue({ items: [{ id: 'a1', actorId: admin.id, actionType: 'ACCOUNT_SUSPENDED', targetEntityType: 'USER', targetEntityId: user.id, reason: 'Verified abuse', beforeState: 'ACTIVE', afterState: 'SUSPENDED', occurredAt: now }], page: 0, size: 20, total: 21 }); renderApp(<App />, client(), ['/admin/audit']); fireEvent.click(await screen.findByRole('button', { name: 'Next' })); await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })))
})
