import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { vi } from 'vitest'
import { App } from '../app/App'
import { ApiError } from '../api/client'
import type { CurrentUser, ManagedBranch, RestaurantOperationsContext, RestaurantOrderDetails, RestaurantStaff } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { menuApi } from './menu/api'
import { menuKeys } from './menu/queryKeys'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { staffInvitationsApi, type StaffInvitation } from './staffInvitationsApi'
import { renderApp, testClient } from '../test/helpers'

const owner: CurrentUser = { id: 'owner', fullName: 'Owner', email: 'owner@example.com', phone: null, status: 'ACTIVE', emailVerified: true, roles: ['RESTAURANT_OWNER'] }
const staffUser: CurrentUser = { ...owner, id: 'staff', fullName: 'Staff', roles: ['RESTAURANT_STAFF'] }
const contexts: RestaurantOperationsContext[] = [
  { restaurantId: 'r1', restaurantName: 'Tayyar Grill', restaurantStatus: 'ACTIVE', role: 'OWNER', branches: [{ branchId: 'b1', branchName: 'Maadi', branchStatus: 'ACTIVE', operationalState: 'OPEN' }] },
  { restaurantId: 'r2', restaurantName: 'Tayyar Kitchen', restaurantStatus: 'ACTIVE', role: 'OWNER', branches: [{ branchId: 'b2', branchName: 'Zamalek', branchStatus: 'ACTIVE', operationalState: 'OPEN' }] },
]
const branch: ManagedBranch = { id: 'b1', restaurantId: 'r1', profile: { name: 'Maadi', addressLine1: 'Street 1', addressLine2: null, city: 'Cairo', region: null, postalCode: null, countryCode: 'EG', phone: null, latitude: null, longitude: null, timezone: 'Africa/Cairo', deliveryModel: 'RESTAURANT_DELIVERY' }, status: 'ACTIVE', paused: false, version: 3, createdAt: '', updatedAt: '' }
const member: RestaurantStaff = { userId: 'u1', fullName: 'Nour Ali', email: 'nour@example.com', createdAt: '2026-09-12T10:00:00Z', accessVerified: true, branches: [] }
const order: RestaurantOrderDetails = { order: { id: '12345678-1234-1234-1234-123456789012', status: 'PLACED', restaurant: { id: 'r1', name: 'Tayyar Grill' }, branch: { id: 'b1', name: 'Maadi' }, merchandiseSubtotal: 100, deliveryFee: 15, discountTotal: 0, finalTotal: 115, currency: 'EGP', version: 2, createdAt: '2026-09-12T10:00:00Z' }, items: [{ menuItemId: 'i1', name: 'Kofta', unitPrice: 100, quantity: 1, lineSubtotal: 100 }], deliveryAddress: { label: 'Home', street: 'Street', building: '1', floor: null, apartment: null, landmark: null, instructions: null, city: 'Cairo', region: null, postalCode: null, countryCode: 'EG', deliveryZoneName: 'Maadi', managedCityName: 'Cairo' }, payment: { method: 'CASH', status: 'PENDING' }, history: [] }

const invitation: StaffInvitation = {
  id: 'invite-1', restaurantId: 'r1', email: member.email, branchIds: [], role: 'STAFF',
  state: 'PENDING', deliveryState: 'SIMULATED', createdAt: '2026-09-12T10:00:00Z', expiresAt: '2026-09-13T10:00:00Z',
}

beforeEach(() => { vi.spyOn(staffInvitationsApi, 'list').mockResolvedValue({ items: [], page: 0, size: 20, total: 0 }) })

function client(user: CurrentUser, available = contexts) { const value = testClient(); value.setQueryData(queryKeys.currentUser, user); value.setQueryData(queryKeys.restaurantContext, available); return value }
afterEach(() => { vi.useRealTimers(); window.localStorage.clear(); vi.restoreAllMocks() })

it('denies anonymous and Customer accounts', async () => {
  const anonymous = testClient(); anonymous.setQueryData(queryKeys.currentUser, null)
  // Settle the lazy workspace before checking the guest redirect.
  await import('./RestaurantApp')
  const first = await act(async () => renderApp(<App />, anonymous, ['/restaurant']))
  expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
  first.unmount()
  const customer = client({ ...owner, roles: ['CUSTOMER'] }, [])
  renderApp(<App />, customer, ['/restaurant'])
  expect(await screen.findByRole('heading', { name: /Your favorites/i })).toBeInTheDocument()
})

it('permits Owner and switches multi-restaurant context', async () => {
  renderApp(<App />, client(owner), ['/restaurant/overview'])
  expect(await screen.findByText('Good work starts here, Tayyar Grill')).toBeInTheDocument()
  fireEvent.change(screen.getByLabelText('Restaurant'), { target: { value: 'r2' } })
  expect(await screen.findByText('Good work starts here, Tayyar Kitchen')).toBeInTheDocument()
})

it('limits Staff navigation and branch choices to server context', async () => {
  const staffContext = [{ ...contexts[0], role: 'STAFF' as const, branches: [contexts[0].branches[0]] }]
  renderApp(<App />, client(staffUser, staffContext), ['/restaurant/orders'])
  expect(await screen.findByRole('heading', { name: 'Order queue' })).toBeInTheDocument()
  expect(screen.getByRole('option', { name: 'Maadi' })).toBeInTheDocument()
  const statuses = within(screen.getByRole('combobox', { name: 'Status' })).getAllByRole('option')
  expect(statuses.map((option) => option.textContent)).toEqual([
    'All active states', 'PLACED', 'ACCEPTED', 'PREPARING', 'READY_FOR_PICKUP',
  ])
  expect(screen.queryByRole('link', { name: 'Staff' })).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Menu' })).not.toBeInTheDocument()
})

it('invites staff by normalized email without presenting an active membership', async () => {
  const create = vi.spyOn(staffInvitationsApi, 'create').mockResolvedValue(invitation)
  vi.mocked(staffInvitationsApi.list).mockResolvedValueOnce({ items: [], page: 0, size: 20, total: 0 })
    .mockResolvedValue({ items: [invitation], page: 0, size: 20, total: 1 })
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(queryKeys.staffPage('r1', 0, 20), { items: [], page: 0, size: 20, total: 0 })
  value.setQueryData(queryKeys.branchPage('r1', 0, 20), { items: [branch], page: 0, size: 20, total: 1 })
  renderApp(<App />, value, ['/restaurant/staff'])
  fireEvent.change(await screen.findByLabelText('Email'), { target: { value: '  NOUR@EXAMPLE.COM ' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send staff invitation' }))
  await waitFor(() => expect(create).toHaveBeenCalledWith('r1', 'nour@example.com', []))
  expect(await screen.findByText('PENDING')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Remove membership' })).not.toBeInTheDocument()
})

it('keeps invitation errors visible in the invitation panel', async () => {
  vi.spyOn(staffInvitationsApi, 'create').mockRejectedValue(new ApiError('Invitation state changed', 409))
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(queryKeys.staffPage('r1', 0, 20), { items: [], page: 0, size: 20, total: 0 })
  value.setQueryData(queryKeys.branchPage('r1', 0, 20), { items: [branch], page: 0, size: 20, total: 1 })
  renderApp(<App />, value, ['/restaurant/staff'])
  fireEvent.change(await screen.findByLabelText('Email'), { target: { value: 'nour@example.com' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send staff invitation' }))
  expect(await screen.findByText('Invitation state changed')).toBeInTheDocument()
})

it('assigns a member to a branch using the authoritative branch version', async () => {
  vi.spyOn(restaurantOperationsApi, 'assignStaff').mockResolvedValue({ ...branch, version: 4 })
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.staffPage('r1', 0, 20), { items: [member], page: 0, size: 20, total: 1 }); value.setQueryData(queryKeys.branchPage('r1', 0, 20), { items: [branch], page: 0, size: 20, total: 1 })
  renderApp(<App />, value, ['/restaurant/staff'])
  fireEvent.click(await screen.findByRole('checkbox', { name: /Maadi/ }))
  await waitFor(() => expect(restaurantOperationsApi.assignStaff).toHaveBeenCalledWith('r1', 'b1', 'u1', 3))
})

it('bounds the assignment matrix and reaches staff and branches beyond the first page', async () => {
  const people = Array.from({ length: 101 }, (_, i) => ({ ...member, userId: `staff-${i + 1}`, fullName: `Staff member ${i + 1}` }))
  const locations = Array.from({ length: 101 }, (_, i) => ({ ...branch, id: `branch-${i + 1}`, version: i + 2,
    profile: { ...branch.profile, name: `Assignment location ${i + 1}` } }))
  people[100].branches = [{ branchId: locations[100].id, branchName: locations[100].profile.name, branchStatus: 'ACTIVE' }]
  const staff = vi.spyOn(restaurantOperationsApi, 'staff').mockImplementation(async (_, page = 0, size = 100) => ({
    items: people.slice(page * size, (page + 1) * size), page, size, total: people.length,
  }))
  const branches = vi.spyOn(restaurantOperationsApi, 'branches').mockImplementation(async (_, page = 0, size = 100) => ({
    items: locations.slice(page * size, (page + 1) * size), page, size, total: locations.length,
  }))
  const unassign = vi.spyOn(restaurantOperationsApi, 'unassignStaff').mockResolvedValue(locations[100])
  renderApp(<App />, client(owner, contexts.slice(0, 1)), ['/restaurant/staff'])
  await screen.findByRole('heading', { name: 'Staff member 1' })
  expect(screen.getAllByRole('checkbox')).toHaveLength(400)
  expect(screen.queryByRole('heading', { name: 'Staff member 101' })).not.toBeInTheDocument()
  for (let index = 1; index <= 5; index++) {
    fireEvent.click(screen.getByRole('button', { name: 'Next staff page' }))
    await screen.findByRole('heading', { name: `Staff member ${index * 20 + 1}` })
  }
  for (let index = 1; index <= 5; index++) {
    fireEvent.click(screen.getByRole('button', { name: 'Next branch page' }))
    await screen.findByText(`Assignment location ${index * 20 + 1}`)
  }
  expect(screen.getAllByRole('checkbox')).toHaveLength(1)
  const lateAssignment = screen.getByRole('checkbox', { name: /^Assignment location 101/ })
  expect(lateAssignment).toBeChecked()
  fireEvent.click(lateAssignment)
  await waitFor(() => expect(unassign).toHaveBeenCalledWith('r1', 'branch-101', 'staff-101', 102))
  expect(staff).toHaveBeenCalledWith('r1', 5, 20)
  expect(branches).toHaveBeenCalledWith('r1', 5, 20)
}, 10_000)

it('returns to the last reachable staff page after removing its final member', async () => {
  const first = { ...member, userId: 'first', fullName: 'First member' }
  const last = { ...member, userId: 'last', fullName: 'Last member' }
  let removed = false
  vi.spyOn(restaurantOperationsApi, 'staff').mockImplementation(async (_, page = 0, size = 100) => ({
    items: page === 0 ? [first] : removed ? [] : [last], page, size, total: removed ? 20 : 21,
  }))
  vi.spyOn(restaurantOperationsApi, 'branches').mockResolvedValue({ items: [branch], page: 0, size: 20, total: 1 })
  vi.spyOn(restaurantOperationsApi, 'removeStaff').mockImplementation(async () => { removed = true })
  renderApp(<App />, client(owner, contexts.slice(0, 1)), ['/restaurant/staff'])
  fireEvent.click(await screen.findByRole('button', { name: 'Next staff page' }))
  await screen.findByRole('heading', { name: 'Last member' })
  fireEvent.click(screen.getByRole('button', { name: 'Remove membership' }))
  fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Remove membership' }))
  expect(await screen.findByRole('heading', { name: 'First member' })).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Last member' })).not.toBeInTheDocument()
})

it('confirms membership removal and explains restaurant-local impact', async () => {
  vi.spyOn(restaurantOperationsApi, 'removeStaff').mockResolvedValue()
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.staffPage('r1', 0, 20), { items: [member], page: 0, size: 20, total: 1 }); value.setQueryData(queryKeys.branchPage('r1', 0, 20), { items: [branch], page: 0, size: 20, total: 1 })
  renderApp(<App />, value, ['/restaurant/staff'])
  fireEvent.click(await screen.findByRole('button', { name: 'Remove membership' }))
  expect(screen.getByText(/does not remove access to any other restaurant/i)).toBeInTheDocument()
  fireEvent.click(screen.getAllByRole('button', { name: 'Remove membership' }).at(-1)!)
  await waitFor(() => expect(restaurantOperationsApi.removeStaff).toHaveBeenCalledWith('r1', 'u1'))
})

it('renders categories, items, and unambiguous branch override values', async () => {
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(menuKeys.menu('r1'), { id: 'm1', restaurantId: 'r1', name: 'Main menu', active: true, currency: 'EGP', version: 1, createdAt: '', updatedAt: '' })
  value.setQueryData(menuKeys.categories('r1'), { items: [{ id: 'c1', name: 'Mains', description: 'Lunch', active: true, position: 0 }], page: 0, size: 100, total: 1, version: 2 })
  value.setQueryData(menuKeys.itemPage('r1', 'c1', 0), { items: [{ id: 'i1', categoryId: 'c1', name: 'Kofta', description: 'Grilled', basePrice: '100.00', active: true, available: true, position: 0 }], page: 0, size: 100, total: 1, version: 2 })
  value.setQueryData(menuKeys.branchOverridePage('r1', 'b1', 0), { items: [{ id: 'i1', categoryId: 'c1', name: 'Kofta', description: 'Grilled', basePrice: 100, baseAvailable: true, priceOverride: 110, availabilityOverride: false, effectivePrice: 110, effectiveAvailable: false, currency: 'EGP' }], page: 0, size: 100, total: 1, version: 3 })
  renderApp(<App />, value, ['/restaurant/menu'])
  fireEvent.click(await screen.findByRole('button', { name: 'Show items for Mains' }))
  expect(await screen.findAllByText('Kofta')).toHaveLength(2)
  expect(screen.getByText(/Restaurant default: 100 EGP · available/)).toBeInTheDocument()
  expect(screen.getByText(/Branch override: 110 EGP · unavailable/)).toBeInTheDocument()
})

it.each([
  { name: "keeps the other editor's availability when the draft clears only price", remotePrice: 110, conflict: false },
  { name: 'requires a choice when the other editor also changes price', remotePrice: 130, conflict: true },
])('$name', async ({ remotePrice, conflict }) => {
  const value = client(owner, contexts.slice(0, 1))
  const menu = { id: 'm1', restaurantId: 'r1', name: 'Main menu', active: true, currency: 'EGP', version: 7, createdAt: '', updatedAt: '' }
  const item = {
    id: 'i1', categoryId: 'c1', name: 'Kofta', description: 'Grilled', basePrice: 100,
    baseAvailable: true, priceOverride: 110, availabilityOverride: false,
    effectivePrice: 110, effectiveAvailable: false, currency: 'EGP',
  }
  value.setQueryData(menuKeys.menu('r1'), menu)
  vi.spyOn(menuApi, 'menu').mockResolvedValue(menu)
  const categories = { items: [], page: 0, size: 100, total: 0, version: 7 }
  value.setQueryData(menuKeys.categories('r1'), categories)
  vi.spyOn(menuApi, 'categories').mockResolvedValue(categories)
  const original = { items: [item], page: 0, size: 100, total: 1, version: 7 }
  value.setQueryData(menuKeys.branchOverridePage('r1', 'b1', 0), original)
  vi.spyOn(menuApi, 'effectiveItems').mockResolvedValue({
    ...original, version: 8, items: [{
      ...item, priceOverride: remotePrice, effectivePrice: remotePrice, availabilityOverride: null, effectiveAvailable: true,
    }],
  })
  const save = vi.spyOn(menuApi, 'setOverride')
    .mockRejectedValueOnce(new ApiError('Outdated menu', 409))
    .mockResolvedValue({ id: 'i1', version: 9 })
  renderApp(<App />, value, ['/restaurant/menu'])
  fireEvent.click(await screen.findByRole('button', { name: 'Edit override' }))
  fireEvent.change(screen.getByRole('textbox', { name: 'Branch price (EGP)' }), { target: { value: '' } })
  const submit = screen.getByRole('button', { name: 'Save override' })
  fireEvent.click(submit)
  await waitFor(() => expect(screen.getByLabelText('Branch availability')).toHaveValue(''))
  expect(save).toHaveBeenNthCalledWith(1, 'r1', 'b1', 'i1', { version: 7, price: null, available: false })
  if (conflict) {
    expect(submit).toBeDisabled()
    fireEvent.click(screen.getByRole('button', { name: 'Keep my price' }))
  }
  await waitFor(() => expect(submit).toBeEnabled())
  fireEvent.click(submit)
  await waitFor(() => expect(save).toHaveBeenNthCalledWith(
    2, 'r1', 'b1', 'i1', { version: 8, price: null, available: null },
  ))
})

it('loads only the opened category and moves an item across a page boundary', async () => {
  const value = client(owner, contexts.slice(0, 1))
  const menu = { id: 'm1', restaurantId: 'r1', name: 'Main menu', active: true, currency: 'EGP', version: 7, createdAt: '', updatedAt: '' }
  value.setQueryData(menuKeys.menu('r1'), menu)
  vi.spyOn(menuApi, 'menu').mockResolvedValue(menu)
  value.setQueryData(menuKeys.categories('r1'), {
    items: [
      { id: 'c1', name: 'Mains', active: true, position: 0 },
      { id: 'c2', name: 'Drinks', active: true, position: 1 },
    ], version: 7,
  })
  vi.spyOn(menuApi, 'categories').mockResolvedValue(value.getQueryData(menuKeys.categories('r1'))!)
  vi.spyOn(menuApi, 'effectiveItems').mockResolvedValue({ items: [], page: 0, size: 100, total: 0, version: 7 })
  const items = vi.spyOn(menuApi, 'items').mockImplementation(async (_, categoryId, page = 0) => ({
    items: Array.from({ length: page === 0 ? 100 : 1 }, (_, i) => {
      const position = page * 100 + i
      return { id: 'i' + position, categoryId, name: 'Item ' + position, description: null, basePrice: '100.00', active: true, available: true, position }
    }), page, size: 100, total: 101, version: 7,
  }))
  const move = vi.spyOn(menuApi, 'moveItem').mockResolvedValue({ id: 'i100', version: 8 })
  renderApp(<App />, value, ['/restaurant/menu'])
  expect(await screen.findByRole('button', { name: 'Show items for Mains' })).toBeInTheDocument()
  expect(items).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole('button', { name: 'Show items for Mains' }))
  fireEvent.click(await screen.findByRole('button', { name: 'Next' }))
  fireEvent.click(await screen.findByRole('button', { name: 'Move Item 100 up' }))

  await waitFor(() => expect(move).toHaveBeenCalledWith('r1', 'c1', 'i100', 'UP', 7))
  expect(items).toHaveBeenCalledWith('r1', 'c1', 1)
  expect(items.mock.calls.every(([, categoryId]) => categoryId === 'c1')).toBe(true)
})

it('disables item creation while its authoritative collection version is unavailable', async () => {
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(menuKeys.menu('r1'), { id: 'm1', restaurantId: 'r1', name: 'Main menu', active: true, currency: 'EGP', version: 1, createdAt: '', updatedAt: '' })
  value.setQueryData(menuKeys.categories('r1'), { items: [{ id: 'c1', name: 'Mains', description: 'Lunch', active: true, position: 0 }], page: 0, size: 100, total: 1, version: 2 })
  vi.spyOn(menuApi, 'items').mockImplementation(() => new Promise(() => undefined))
  renderApp(<App />, value, ['/restaurant/menu'])
  fireEvent.change(await screen.findByLabelText('Category'), { target: { value: 'c1' } })
  expect(screen.getByRole('button', { name: 'Add item' })).toBeDisabled()
})

it('renders a real delivery Zone rule for editing', async () => {
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(['geography', 'cities'], { items: [{ id: 'city1', cityId: null, name: 'Cairo', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  value.setQueryData(['geography', 'zones', 'city1'], { items: [{ id: 'z1', cityId: 'city1', name: 'Maadi Zone', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  value.setQueryData(queryKeys.deliveryRules('r1', 'b1'), { items: [{ id: 'd1', branchId: 'b1', deliveryZoneId: 'z1', zoneName: 'Maadi Zone', cityName: 'Cairo', currency: 'EGP', rule: { deliveryFee: '15.00', minimumOrder: '75.00', etaMinMinutes: 20, etaMaxMinutes: 35, enabled: true }, version: 2, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/delivery'])
  expect(await screen.findByRole('heading', { name: 'Maadi Zone, Cairo' })).toBeInTheDocument()
  expect(screen.getByText(/15 EGP fee · 75 EGP minimum/)).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Edit' }))
  expect(screen.getByRole('heading', { name: 'Edit zone rule' })).toBeInTheDocument()
})

it('shows a failed branch operation and retains the authoritative branch status', async () => {
  const update = vi.spyOn(restaurantOperationsApi, 'updateBranchOperation').mockRejectedValue(new ApiError('Pause declined', 409))
  vi.spyOn(restaurantOperationsApi, 'branches').mockResolvedValue({ items: [branch], page: 0, size: 100, total: 1 })
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(queryKeys.branches('r1'), { items: [branch], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/branches'])
  fireEvent.click(await screen.findByRole('button', { name: 'Pause' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Pause declined')
  expect(screen.getByRole('button', { name: 'Pause' })).toBeEnabled()
  expect(update).toHaveBeenCalledTimes(1)
})

it('reports failed membership removal inside the confirmation dialog', async () => {
  const remove = vi.spyOn(restaurantOperationsApi, 'removeStaff').mockRejectedValue(new TypeError('Lost connection'))
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(queryKeys.staffPage('r1', 0, 20), { items: [member], page: 0, size: 20, total: 1 })
  value.setQueryData(queryKeys.branchPage('r1', 0, 20), { items: [branch], page: 0, size: 20, total: 1 })
  renderApp(<App />, value, ['/restaurant/staff'])
  fireEvent.click(await screen.findByRole('button', { name: 'Remove membership' }))
  const dialog = screen.getByRole('alertdialog')
  fireEvent.click(within(dialog).getByRole('button', { name: 'Remove membership' }))
  expect(await within(dialog).findByRole('alert')).toHaveTextContent('Could not remove this staff membership.')
  expect(dialog).toBeInTheDocument()
  expect(remove).toHaveBeenCalledTimes(1)
})

it('normalizes numeric Branch coordinates to strings and saves them unchanged', async () => {
  const numericBranch: ManagedBranch = { ...branch, profile: { ...branch.profile, latitude: 30.0444, longitude: 31.2357 } }
  const update = vi.spyOn(restaurantOperationsApi, 'updateBranch').mockResolvedValue(numericBranch)
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.branches('r1'), { items: [numericBranch], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/branches'])
  fireEvent.click(await screen.findByRole('button', { name: 'Edit profile' }))
  expect(screen.getByLabelText('Latitude')).toHaveValue('30.0444')
  expect(screen.getByLabelText('Longitude')).toHaveValue('31.2357')
  fireEvent.click(screen.getByRole('button', { name: 'Save branch' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('r1', 'b1', expect.objectContaining({ latitude: '30.0444', longitude: '31.2357' }), 3))
})

it('normalizes numeric delivery money to decimal strings and saves it unchanged', async () => {
  const update = vi.spyOn(restaurantOperationsApi, 'updateDeliveryRule').mockResolvedValue({ id: 'd1', branchId: 'b1', deliveryZoneId: 'z1', zoneName: 'Maadi Zone', cityName: 'Cairo', currency: 'EGP', rule: { deliveryFee: 15, minimumOrder: 75, etaMinMinutes: 20, etaMaxMinutes: 35, enabled: true }, version: 3, createdAt: '', updatedAt: '' })
  const value = client(owner, contexts.slice(0, 1))
  value.setQueryData(['geography', 'cities'], { items: [{ id: 'city1', cityId: null, name: 'Cairo', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  value.setQueryData(['geography', 'zones', 'city1'], { items: [{ id: 'z1', cityId: 'city1', name: 'Maadi Zone', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  value.setQueryData(queryKeys.deliveryRules('r1', 'b1'), { items: [{ id: 'd1', branchId: 'b1', deliveryZoneId: 'z1', zoneName: 'Maadi Zone', cityName: 'Cairo', currency: 'EGP', rule: { deliveryFee: 15, minimumOrder: 75, etaMinMinutes: 20, etaMaxMinutes: 35, enabled: true }, version: 2, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/delivery'])
  fireEvent.click(await screen.findByRole('button', { name: 'Edit' }))
  expect(screen.getByLabelText('Delivery fee (EGP)')).toHaveValue('15')
  expect(screen.getByLabelText('Minimum order (EGP)')).toHaveValue('75')
  fireEvent.click(screen.getByRole('button', { name: 'Save rule' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('r1', 'b1', 'z1', expect.objectContaining({ deliveryFee: '15', minimumOrder: '75' }), 2))
})

it('keeps a configured zone identifiable and editable outside the current city options', async () => {
  const value = client(owner, contexts.slice(0, 1))
  const cairo = { id: 'city1', cityId: null, name: 'Cairo', active: true, version: 0, createdAt: '', updatedAt: '' }
  const giza = { ...cairo, id: 'city2', name: 'Giza' }
  const cairoZone = { ...cairo, id: 'zone-1', cityId: cairo.id, name: 'Maadi' }
  const rule = { deliveryFee: 15, minimumOrder: 75, etaMinMinutes: 20, etaMaxMinutes: 35, enabled: true }
  const current = {
    id: 'rule-1', branchId: 'b1', deliveryZoneId: cairoZone.id, zoneName: cairoZone.name, cityName: cairo.name,
    currency: 'EGP', rule, version: 2, createdAt: '', updatedAt: '',
  }
  const remote = { ...current, id: 'rule-2', deliveryZoneId: 'zone-101', zoneName: 'West District', cityName: giza.name }
  value.setQueryData(['geography', 'cities'], { items: [cairo, giza], page: 0, size: 100, total: 2 })
  value.setQueryData(['geography', 'zones', cairo.id], { items: [cairoZone], page: 0, size: 100, total: 1 })
  value.setQueryData(['geography', 'zones', giza.id], { items: [{ ...cairoZone, id: 'zone-2', cityId: giza.id, name: 'First District' }], page: 0, size: 100, total: 101 })
  value.setQueryData(queryKeys.deliveryRules('r1', 'b1'), { items: [current, remote], page: 0, size: 100, total: 2 })
  const update = vi.spyOn(restaurantOperationsApi, 'updateDeliveryRule').mockResolvedValue({ ...remote, version: 3 })
  renderApp(<App />, value, ['/restaurant/delivery'])

  expect(await screen.findByRole('heading', { name: 'Maadi, Cairo' })).toBeInTheDocument()
  const outOfPage = screen.getByRole('heading', { name: 'West District, Giza' }).closest('article')!
  fireEvent.click(within(outOfPage).getByRole('button', { name: 'Edit' }))
  fireEvent.change(screen.getByRole('combobox', { name: 'City' }), { target: { value: giza.id } })
  expect(screen.getAllByText('West District, Giza')).toHaveLength(2)
  fireEvent.click(screen.getByRole('button', { name: 'Save rule' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('r1', 'b1', remote.deliveryZoneId, expect.anything(), 2))
})

it('refreshes a stale Branch editor to the authoritative version without retrying', async () => {
  const update = vi.spyOn(restaurantOperationsApi, 'updateBranch').mockRejectedValueOnce(new ApiError('Branch changed', 409)).mockResolvedValueOnce({ ...branch, version: 5 })
  vi.spyOn(restaurantOperationsApi, 'branches').mockResolvedValue({ items: [{ ...branch, version: 5 }], page: 0, size: 100, total: 1 })
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.branches('r1'), { items: [branch], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/branches'])
  fireEvent.click(await screen.findByRole('button', { name: 'Edit profile' })); fireEvent.click(screen.getByRole('button', { name: 'Save branch' }))
  await waitFor(() => expect(restaurantOperationsApi.branches).toHaveBeenCalledWith('r1'))
  expect(update).toHaveBeenCalledTimes(1)
  fireEvent.click(screen.getByRole('button', { name: 'Save branch' }))
  await waitFor(() => expect(update).toHaveBeenLastCalledWith('r1', 'b1', expect.anything(), 5))
})

it('keeps polling an empty visible queue, shows the first Order, and stops while hidden', async () => {
  vi.useFakeTimers()
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
  const orders = vi.spyOn(restaurantOperationsApi, 'orders').mockResolvedValue({ items: [order.order], page: 0, size: 20, total: 1 })
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.restaurantOrders('r1', null, null, 0), { items: [], page: 0, size: 20, total: 0 })
  renderApp(<App />, value, ['/restaurant/orders'])
  expect(screen.getByText('No orders match these filters.')).toBeInTheDocument()
  const queue = screen.getByRole('table')
  expect(queue.parentElement).toHaveClass('restaurant-orders-table')
  expect(within(queue).getByRole('columnheader', { name: 'Branch' })).toHaveAttribute('scope', 'col')
  await act(async () => { await vi.advanceTimersByTimeAsync(15_001) })
  expect(screen.getByText(`#${order.order.id.slice(0, 8)}`)).toBeInTheDocument()
  const visibleCalls = orders.mock.calls.length
  visibility.mockReturnValue('hidden')
  await act(async () => { await vi.advanceTimersByTimeAsync(30_000) })
  expect(orders).toHaveBeenCalledTimes(visibleCalls)
})

it('closes the previous Restaurant editor and never submits its context after a switch', async () => {
  const r2Branch = { ...branch, id: 'b2', restaurantId: 'r2', profile: { ...branch.profile, name: 'Zamalek' }, version: 8 }
  const update = vi.spyOn(restaurantOperationsApi, 'updateBranch').mockResolvedValue(r2Branch)
  const value = client(owner); value.setQueryData(queryKeys.branches('r1'), { items: [branch], page: 0, size: 100, total: 1 }); value.setQueryData(queryKeys.branches('r2'), { items: [r2Branch], page: 0, size: 100, total: 1 })
  renderApp(<App />, value, ['/restaurant/branches'])
  fireEvent.click(await screen.findByRole('button', { name: 'Edit profile' })); expect(screen.getByRole('heading', { name: 'Edit Maadi' })).toBeInTheDocument()
  fireEvent.change(screen.getByLabelText('Restaurant'), { target: { value: 'r2' } })
  expect(screen.queryByRole('heading', { name: 'Edit Maadi' })).not.toBeInTheDocument()
  fireEvent.click(await screen.findByRole('button', { name: 'Edit profile' })); fireEvent.click(screen.getByRole('button', { name: 'Save branch' }))
  await waitFor(() => expect(update).toHaveBeenCalledWith('r2', 'b2', expect.anything(), 8))
})

it('closes a delivery editor when its Branch changes', async () => {
  const twoBranches = [{ ...contexts[0], branches: [...contexts[0].branches, { branchId: 'b2', branchName: 'Zamalek', branchStatus: 'ACTIVE', operationalState: 'OPEN' }] }]
  const value = client(owner, twoBranches)
  value.setQueryData(['geography', 'cities'], { items: [{ id: 'city1', cityId: null, name: 'Cairo', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 }); value.setQueryData(['geography', 'zones', 'city1'], { items: [{ id: 'z1', cityId: 'city1', name: 'Maadi Zone', active: true, version: 0, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 }); value.setQueryData(queryKeys.deliveryRules('r1', 'b1'), { items: [{ id: 'd1', branchId: 'b1', deliveryZoneId: 'z1', zoneName: 'Maadi Zone', cityName: 'Cairo', currency: 'EGP', rule: { deliveryFee: 15, minimumOrder: 75, etaMinMinutes: 20, etaMaxMinutes: 35, enabled: true }, version: 2, createdAt: '', updatedAt: '' }], page: 0, size: 100, total: 1 }); value.setQueryData(queryKeys.deliveryRules('r1', 'b2'), { items: [], page: 0, size: 100, total: 0 })
  renderApp(<App />, value, ['/restaurant/delivery']); fireEvent.click(await screen.findByRole('button', { name: 'Edit' })); expect(screen.getByRole('heading', { name: 'Edit zone rule' })).toBeInTheDocument()
  fireEvent.change(screen.getByLabelText('Branch'), { target: { value: 'b2' } })
  expect(screen.getByRole('heading', { name: 'Add zone rule' })).toBeInTheDocument()
})

it('keeps mobile Owner navigation links and the Customer return path accessibly named', async () => {
  renderApp(<App />, client(owner, contexts.slice(0, 1)), ['/restaurant/overview'])
  expect(await screen.findByRole('link', { name: 'Overview' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Menu' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Return to Customer app' })).toBeInTheDocument()
})

it('associates delivery validation feedback with the invalid field', async () => {
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(['geography', 'cities'], { items: [], page: 0, size: 100, total: 0 }); value.setQueryData(queryKeys.deliveryRules('r1', 'b1'), { items: [], page: 0, size: 100, total: 0 })
  renderApp(<App />, value, ['/restaurant/delivery'])
  fireEvent.change(screen.getByLabelText('Delivery fee (EGP)'), { target: { value: 'invalid' } }); fireEvent.click(screen.getByRole('button', { name: 'Add rule' }))
  const field = screen.getByLabelText('Delivery fee (EGP)')
  await waitFor(() => expect(field).toHaveAttribute('aria-describedby', 'delivery-fee-error'))
  expect(screen.getByText('Enter a non-negative amount with up to 2 decimals.')).toHaveAttribute('id', 'delivery-fee-error')
})

it('refetches rather than retrying an order transition after a stale 409', async () => {
  vi.spyOn(restaurantOperationsApi, 'transitionOrder').mockRejectedValue(new ApiError('Order changed', 409))
  vi.spyOn(restaurantOperationsApi, 'order').mockResolvedValue(order)
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.restaurantOrder('r1', order.order.id), order)
  renderApp(<App />, value, [`/restaurant/orders/${order.order.id}`])
  fireEvent.click(await screen.findByRole('button', { name: /Accept order for order/ }))
  expect(await screen.findByText(/changed elsewhere/i)).toBeInTheDocument()
  expect(restaurantOperationsApi.transitionOrder).toHaveBeenCalledTimes(1)
  await waitFor(() => expect(restaurantOperationsApi.order).toHaveBeenCalled())
})

it.each([
  ['PLACED', 'Accept order', 'accept'], ['PLACED', 'Reject order', 'reject'],
  ['ACCEPTED', 'Start preparation', 'start-preparation'], ['PREPARING', 'Mark ready for pickup', 'ready-for-pickup'],
] as const)('uses the explicit %s transition action %s', async (status, label, action) => {
  const details = { ...order, order: { ...order.order, status } }
  vi.spyOn(restaurantOperationsApi, 'transitionOrder').mockResolvedValue({ ...details.order, status: action === 'accept' ? 'ACCEPTED' : action === 'reject' ? 'REJECTED' : action === 'start-preparation' ? 'PREPARING' : 'READY_FOR_PICKUP' })
  const value = client(owner, contexts.slice(0, 1)); value.setQueryData(queryKeys.restaurantOrder('r1', order.order.id), details)
  renderApp(<App />, value, [`/restaurant/orders/${order.order.id}`])
  if (action === 'reject') fireEvent.change(await screen.findByLabelText('Rejection reason'), { target: { value: 'Sold out' } })
  fireEvent.click(await screen.findByRole('button', { name: new RegExp(label) }))
  await waitFor(() => expect(restaurantOperationsApi.transitionOrder).toHaveBeenCalledWith(order.order.id, action, 2, action === 'reject' ? 'Sold out' : ''))
})
