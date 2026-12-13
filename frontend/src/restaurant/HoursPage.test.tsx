import { fireEvent, screen, waitFor } from '@testing-library/react'
import { vi } from 'vitest'
import { queryKeys } from '../api/queryKeys'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { renderApp, testClient } from '../test/helpers'
import { HoursPage } from './HoursPage'
import { RestaurantContextProvider } from './RestaurantContext'

afterEach(() => vi.restoreAllMocks())

it('keeps the full cached schedule when editing and uses the selected branch snapshot', async () => {
  const client = testClient()
  const monday = { weekday: 1, opensAt: '09:00', closesAt: '22:00' }
  const second = { weekly: [{ ...monday, weekday: 3 }], special: [], version: 7 }
  const first = {
    weekly: [monday],
    special: [{ date: '2026-12-25', opensAt: null, closesAt: null }],
    version: 7,
  }
  client.setQueryData(queryKeys.branches('r'), {
    items: [{ id: 'maadi', profile: { name: 'Maadi' } }, { id: 'dokki', profile: { name: 'Dokki' } }],
  })
  client.setQueryData(queryKeys.branchHours('r', 'maadi'), first)
  client.setQueryData(queryKeys.branchHours('r', 'dokki'), second)
  const save = vi.spyOn(restaurantOperationsApi, 'updateHours').mockImplementation(async (_, __, input) => input)
  renderApp(
    <RestaurantContextProvider contexts={[{ restaurantId: 'r', restaurantName: 'Grill', restaurantStatus: 'ACTIVE', role: 'OWNER', branches: [] }]}>
      <HoursPage />
    </RestaurantContextProvider>,
    client,
  )

  expect(screen.getByRole('checkbox', { name: 'Monday' })).toBeChecked()
  expect(screen.getByRole('button', { name: 'Save schedule' })).toBeDisabled()
  fireEvent.click(screen.getByRole('checkbox', { name: 'Tuesday' }))
  fireEvent.click(screen.getByRole('button', { name: 'Save schedule' }))
  await waitFor(() => expect(save).toHaveBeenCalledWith('r', 'maadi', {
    ...first, weekly: [monday, { ...monday, weekday: 2 }],
  }))

  fireEvent.change(screen.getByLabelText('Branch'), { target: { value: 'dokki' } })
  expect(screen.getByRole('checkbox', { name: 'Wednesday' })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: 'Monday' })).not.toBeChecked()
  expect(screen.getByRole('button', { name: 'Save schedule' })).toBeDisabled()
})
