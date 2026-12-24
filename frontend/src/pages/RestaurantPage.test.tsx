import { act, fireEvent, screen, waitFor } from '@testing-library/react'
import { Route, Routes } from 'react-router-dom'
import { vi } from 'vitest'
import { addressApi } from '../api/addresses'
import { ApiError } from '../api/client'
import { cartApi } from '../api/cart'
import { discoveryApi, MenuVersionChanged } from '../api/discovery'
import type { Branch, Cart, CurrentUser, Menu, Restaurant } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { renderApp, testClient } from '../test/helpers'
import { RestaurantPage } from './RestaurantPage'

const user: CurrentUser = { id: 'u', fullName: 'Mona', email: 'mona@example.com', phone: null, status: 'ACTIVE', emailVerified: false, roles: ['CUSTOMER'] }
const restaurant: Restaurant = { id: 'r2', name: 'New Place', description: 'Burgers', branchCount: 1, openNow: true, serviceable: true, minimumDeliveryFee: 10, minimumOrder: 50, minimumEtaMinutes: 20, currency: 'EGP' }
const branch: Branch = { id: 'b2', name: 'Maadi', addressLine1: 'Road 9', city: 'Cairo', timezone: 'Africa/Cairo', openNow: true, state: 'ACTIVE', supportsCheckout: true, serviceable: true, deliveryFee: 10, minimumOrder: 50, etaMinMinutes: 20, etaMaxMinutes: 30, currency: 'EGP' }
const menu: Menu = { id: 'm2', branchId: 'b2', name: 'Menu', currency: 'EGP', version: 3, categories: { items: [{ id: 'cat', name: 'Popular', description: '', items: { items: [{ id: 'i2', name: 'New Burger', description: 'Fresh', effectivePrice: 120, effectiveAvailability: true }], page: 0, size: 100, total: 1 } }], page: 0, size: 100, total: 1 } }
const oldCart: Cart = { id: 'c1', branch: { id: 'b1', restaurantId: 'r1', name: 'Zamalek', restaurantName: 'Old Place', state: 'ACTIVE', openNow: true }, items: [{ id: 'l1', menuItemId: 'i1', name: 'Old item', quantity: 1, acknowledgedUnitPrice: 90, currentUnitPrice: 90, priceChanged: false, currentlyAvailable: true, lineSubtotal: 90, version: 1 }], merchandiseSubtotal: 90, currency: 'EGP', version: 6 }

function setup(branches: Branch[] = [branch], menuPage: Menu = menu, account = user) {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, account)
  client.setQueryData(queryKeys.cart, oldCart)
  client.setQueryData(queryKeys.addresses, { items: [], page: 0, size: 100, total: 0 })
  client.setQueryData(['restaurant', 'r2'], restaurant)
  client.setQueryData(['restaurant-branches', 'r2', undefined], { pages: [{ items: branches, page: 0, size: 100, total: branches.length }], pageParams: [0] })
  client.setQueryData(['restaurant-menu', 'r2', 'b2'], { pages: [menuPage], pageParams: [{ page: 0 }] })
  return renderApp(<Routes><Route path="/restaurants/:restaurantId" element={<RestaurantPage />} /></Routes>, client, ['/restaurants/r2'])
}

afterEach(() => vi.restoreAllMocks())

it('lets an operations-only account browse without loading or exposing customer controls', () => {
  const addresses = vi.spyOn(addressApi, 'list')
  const cart = vi.spyOn(cartApi, 'get')
  setup([branch], menu, { ...user, roles: ['ADMIN'] })

  expect(screen.getByRole('heading', { name: 'New Burger' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Add New Burger to cart' })).not.toBeInTheDocument()
  expect(screen.queryByRole('combobox', { name: 'Saved delivery address' })).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: /cart with/i })).not.toBeInTheDocument()
  expect(addresses).not.toHaveBeenCalled()
  expect(cart).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole('button', { name: 'Open account menu' }))
  expect(screen.getByRole('button', { name: 'Sign out' })).toBeInTheDocument()
})

it('requires explicit confirmation before replacing a cross-branch cart', async () => {
  vi.spyOn(cartApi, 'add').mockRejectedValue(new ApiError('Cart belongs to another branch; explicitly replace it to continue', 409, { code: 'CONFLICT', message: 'Cart belongs to another branch; explicitly replace it to continue' }))
  vi.spyOn(cartApi, 'replace').mockResolvedValue({ ...oldCart, branch: { ...oldCart.branch, id: 'b2', restaurantId: 'r2', restaurantName: 'New Place', name: 'Maadi' }, version: 0 })
  setup()
  fireEvent.click(screen.getByRole('button', { name: 'Add New Burger to cart' }))
  expect(await screen.findByRole('alertdialog', { name: 'Replace your current cart?' })).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Replace cart' }))
  await waitFor(() => expect(cartApi.replace).toHaveBeenCalledWith({ branchId: 'b2', menuItemId: 'i2', quantity: 1, cartId: 'c1', cartVersion: 6 }))
})

it('uses the selected branch availability rather than the restaurant aggregate', async () => {
  const closed = { ...branch, id: 'closed', name: 'Closed branch', openNow: false, state: 'CLOSED' }
  const paused = { ...branch, id: 'paused', name: 'Paused branch', openNow: false, state: 'PAUSED' }
  vi.spyOn(discoveryApi, 'menu').mockResolvedValue(menu)
  setup([branch, closed, paused])
  expect(screen.getByText('Open now')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Share restaurant' })).not.toBeInTheDocument()

  const select = screen.getByRole('combobox', { name: /Ordering from/i })
  fireEvent.change(select, { target: { value: closed.id } })
  expect(screen.getByText('Closed')).toBeInTheDocument()
  expect(screen.queryByText('Open now')).not.toBeInTheDocument()

  fireEvent.change(select, { target: { value: paused.id } })
  expect(screen.getByText('Paused')).toBeInTheDocument()
  fireEvent.change(select, { target: { value: branch.id } })
  expect(screen.getByText('Open now')).toBeInTheDocument()
})

it('shows a serviceable branch menu without order controls when fulfillment is unsupported', () => {
  setup([{ ...branch, supportsCheckout: false }])
  expect(screen.getByText(/cannot fulfill orders through Tayyar/i)).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'New Burger' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Add New Burger to cart' })).not.toBeInTheDocument()
})

it('keeps earlier items when paging and drops cached items when the menu refreshes', async () => {
  const category = menu.categories.items[0]
  const first = { ...category, items: { ...category.items, size: 1, total: 2 } }
  const second = {
    ...first,
    items: { page: 1, size: 1, total: 2, items: [{ ...first.items.items[0], id: 'i3', name: 'Next Burger' }] },
  }
  const load = vi.spyOn(discoveryApi, 'menu').mockResolvedValue({ ...menu, categories: { ...menu.categories, items: [second] } })
  const { client } = setup([branch], { ...menu, categories: { ...menu.categories, items: [first] } })

  fireEvent.click(screen.getByRole('button', { name: 'Load more items in Popular' }))
  expect(await screen.findByRole('heading', { name: 'Next Burger' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'New Burger' })).toBeInTheDocument()
  expect(load).toHaveBeenCalledExactlyOnceWith('r2', 'b2', { categoryId: 'cat', itemPage: 1, expectedVersion: 3 })
  expect(screen.queryByRole('button', { name: 'Load more items in Popular' })).not.toBeInTheDocument()

  act(() => {
    client.setQueryData(['restaurant-menu', 'r2', 'b2'], { pages: [{ ...menu, version: 4 }], pageParams: [{ page: 0 }] })
  })
  await waitFor(() => expect(screen.queryByRole('heading', { name: 'Next Burger' })).not.toBeInTheDocument())
  expect(screen.getByRole('heading', { name: 'New Burger' })).toBeInTheDocument()
})

it('offers to reload when the requested item page belongs to a newer menu version', async () => {
  const original = menu.categories.items[0]
  const category = { ...original, items: { ...original.items, size: 1, total: 2 } }
  vi.spyOn(discoveryApi, 'menu')
    .mockRejectedValueOnce(new MenuVersionChanged())
    .mockResolvedValueOnce({ ...menu, version: 4 })
  setup([branch], { ...menu, categories: { ...menu.categories, items: [category] } })
  fireEvent.click(screen.getByRole('button', { name: 'Load more items in Popular' }))
  expect(await screen.findByText('The restaurant updated this menu.')).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Reload menu' }))
  expect(await screen.findByRole('heading', { name: 'New Burger' })).toBeInTheDocument()
  expect(screen.queryByText('The restaurant updated this menu.')).not.toBeInTheDocument()
})
