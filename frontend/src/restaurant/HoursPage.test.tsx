import { act, fireEvent, screen, waitFor } from '@testing-library/react'
import { vi } from 'vitest'
import type { ManagedBranch } from '../api/contracts'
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

it('keeps unsaved hours when a branch or schedule refresh fails and recovers', async () => {
  const client = testClient()
  const branchKey = queryKeys.branches('r')
  const hoursKey = queryKeys.branchHours('r', 'maadi')
  const branches = { items: [{ id: 'maadi', profile: { name: 'Maadi' } } as ManagedBranch], page: 0, size: 20, total: 1 }
  const monday = { weekday: 1, opensAt: '09:00', closesAt: '22:00' }
  const schedule = { weekly: [monday], special: [], version: 7 }
  client.setQueryData(branchKey, branches)
  client.setQueryData(hoursKey, schedule)
  vi.spyOn(restaurantOperationsApi, 'branches').mockRejectedValueOnce(new TypeError('offline')).mockResolvedValue(branches)
  vi.spyOn(restaurantOperationsApi, 'hours').mockRejectedValueOnce(new TypeError('offline')).mockResolvedValue(schedule)
  const save = vi.spyOn(restaurantOperationsApi, 'updateHours').mockImplementation(async (_, __, input) => input)
  renderApp(
    <RestaurantContextProvider contexts={[{ restaurantId: 'r', restaurantName: 'Grill', restaurantStatus: 'ACTIVE', role: 'OWNER', branches: [] }]}>
      <HoursPage />
    </RestaurantContextProvider>,
    client,
  )

  fireEvent.click(screen.getByRole('checkbox', { name: 'Tuesday' }))
  await act(() => client.refetchQueries({ queryKey: branchKey, exact: true }))
  await screen.findByText('Branches could not be loaded')
  expect(screen.getByRole('checkbox', { name: 'Tuesday' })).toBeChecked()
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
  await waitFor(() => expect(screen.queryByText('Branches could not be loaded')).not.toBeInTheDocument())

  await act(() => client.refetchQueries({ queryKey: hoursKey, exact: true }))
  await screen.findByText('Schedule could not be loaded')
  expect(screen.getByRole('checkbox', { name: 'Tuesday' })).toBeChecked()
  expect(screen.getByRole('button', { name: 'Save schedule' })).toBeDisabled()
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
  await waitFor(() => expect(screen.getByRole('button', { name: 'Save schedule' })).toBeEnabled())
  fireEvent.click(screen.getByRole('button', { name: 'Save schedule' }))
  await waitFor(() => expect(save).toHaveBeenCalledWith('r', 'maadi', {
    ...schedule, weekly: [monday, { ...monday, weekday: 2 }],
  }))
})
