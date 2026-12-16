import { fireEvent, screen } from '@testing-library/react'
import { vi } from 'vitest'
import { discoveryApi } from '../api/discovery'
import { queryKeys } from '../api/queryKeys'
import { demoRestaurants } from '../demo/data'
import { renderApp, testClient } from '../test/helpers'
import { HomePage } from './HomePage'

afterEach(() => vi.restoreAllMocks())

it('appends the next restaurant page and starts a new list when the search changes', async () => {
  const template = demoRestaurants[0]
  const requests = vi.spyOn(discoveryApi, 'restaurants').mockImplementation(async ({ page = 0, query } = {}) => {
    const name = query ? 'Search result' : page === 0 ? 'First restaurant' : 'Second restaurant'
    return { page, size: 1, total: query ? 1 : 2, items: [{ ...template, id: name, name, minimumEtaMinutes: 23 }] }
  })
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, null)
  client.setQueryData(queryKeys.zones, { items: [], page: 0, size: 100, total: 0 })
  renderApp(<HomePage />, client)

  expect(await screen.findByRole('heading', { name: 'First restaurant' })).toBeInTheDocument()
  expect(screen.getByText('From 23 min')).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Load more restaurants' }))
  expect(await screen.findByRole('heading', { name: 'Second restaurant' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'First restaurant' })).toBeInTheDocument()

  const search = 'kofta'
  fireEvent.change(screen.getByPlaceholderText('Search restaurants, dishes, or cuisines'), { target: { value: search } })
  expect(await screen.findByRole('heading', { name: 'Search result' })).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Second restaurant' })).not.toBeInTheDocument()
  expect(requests).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0, query: search }))
})
