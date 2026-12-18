import { fireEvent, screen, waitFor } from '@testing-library/react'
import { vi } from 'vitest'
import { useLocation } from 'react-router-dom'
import type { CurrentUser, Restaurant } from '../api/contracts'
import { favoriteApi } from '../api/favorites'
import { queryKeys } from '../api/queryKeys'
import { renderApp, testClient } from '../test/helpers'
import { FavoriteButton } from './FavoriteButton'
import { RestaurantCard } from './RestaurantCard'

const user: CurrentUser = { id: 'u1', fullName: 'Mona', email: 'mona@example.com', phone: null, status: 'ACTIVE', emailVerified: false, roles: ['CUSTOMER'] }
const restaurant: Restaurant = { id: 'r1', name: 'Tayyar Grill', description: 'Fresh grills', branchCount: 1, openNow: true, serviceable: true, minimumDeliveryFee: 20, minimumOrder: 50, minimumEtaMinutes: 25, currency: 'EGP' }
const LocationProbe = () => <span data-testid="location">{useLocation().pathname}</span>

afterEach(() => vi.restoreAllMocks())

it('signposts authentication for an anonymous favorite click', () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, null)
  renderApp(<><FavoriteButton restaurantId="r1" restaurantName="Tayyar Grill" /><LocationProbe /></>, client, ['/'])
  fireEvent.click(screen.getByRole('button', { name: 'Save Tayyar Grill to favorites' }))
  expect(screen.getByTestId('location')).toHaveTextContent('/login')
})

it('adds and removes favorites with authoritative state', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  let favorite = false
  vi.spyOn(favoriteApi, 'membership').mockImplementation(async () => ({ savedRestaurantIds: favorite ? ['r1'] : [] }))
  const add = vi.spyOn(favoriteApi, 'add').mockImplementation(async () => { favorite = true })
  const remove = vi.spyOn(favoriteApi, 'remove').mockImplementation(async () => { favorite = false })
  renderApp(<FavoriteButton restaurantId="r1" restaurantName="Tayyar Grill" />, client)
  const save = await screen.findByRole('button', { name: 'Save Tayyar Grill to favorites' })
  await waitFor(() => expect(save).toBeEnabled())
  fireEvent.click(save)
  await waitFor(() => expect(add).toHaveBeenCalledWith('r1'))
  const saved = await screen.findByRole('button', { name: 'Remove Tayyar Grill from favorites' })
  expect(saved).toHaveAttribute('aria-pressed', 'true')
  await waitFor(() => expect(saved).toBeEnabled())
  fireEvent.click(saved)
  await waitFor(() => expect(remove).toHaveBeenCalledWith('r1'))
})

it('recognizes a saved restaurant from a bounded membership request shared by the visible cards', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  const list = vi.spyOn(favoriteApi, 'list')
  const membership = vi.spyOn(favoriteApi, 'membership').mockResolvedValue({ savedRestaurantIds: ['r3'] })
  const ids = ['r1', 'r2', 'r3']
  const visible = [restaurant, { ...restaurant, id: 'r2', name: 'Pizza House' }, { ...restaurant, id: 'r3', name: 'Koshary Corner' }]
  renderApp(<>{visible.map((item) => <RestaurantCard key={item.id} restaurant={item} favoriteScope={ids} />)}</>, client)
  expect(await screen.findByRole('button', { name: 'Remove Koshary Corner from favorites' })).toHaveAttribute('aria-pressed', 'true')
  expect(membership).toHaveBeenCalledOnce()
  expect(membership).toHaveBeenCalledWith(ids)
  expect(list).not.toHaveBeenCalled()
})

it('shows a failed save and allows retry without guessing membership', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  vi.spyOn(favoriteApi, 'membership').mockResolvedValue({ savedRestaurantIds: [] })
  const add = vi.spyOn(favoriteApi, 'add').mockRejectedValueOnce(new Error('Connection interrupted')).mockResolvedValue()
  renderApp(<FavoriteButton restaurantId="r1" restaurantName="Tayyar Grill" />, client)
  const save = screen.getByRole('button', { name: 'Save Tayyar Grill to favorites' })
  await waitFor(() => expect(save).toBeEnabled())
  fireEvent.click(save)
  expect(await screen.findByRole('alert')).toHaveTextContent('Could not change this favorite. Try again.')
  expect(save).toHaveAttribute('aria-pressed', 'false')
  fireEvent.click(save)
  await waitFor(() => expect(add).toHaveBeenCalledTimes(2))
})
