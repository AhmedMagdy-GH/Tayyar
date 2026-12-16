import { fireEvent, screen, waitFor } from '@testing-library/react'
import { vi } from 'vitest'
import { addressApi } from '../api/addresses'
import type { Address, CurrentUser } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { renderApp, testClient } from '../test/helpers'
import { AddressesPage } from './AddressesPage'

const user: CurrentUser = { id: 'u', fullName: 'Mona', email: 'mona@example.com', phone: null, status: 'ACTIVE', emailVerified: false, roles: ['CUSTOMER'] }
const address: Address = { id: 'a1', profile: { label: 'Work', street: 'Tahrir Street', building: '12', floor: null, apartment: null, landmark: null, instructions: null, city: 'Cairo', region: null, postalCode: null, countryCode: 'EG', latitude: null, longitude: null }, deliveryZoneId: null, isDefault: false, version: 4, createdAt: '', updatedAt: '' }

it('uses the address version when setting a real default address', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  client.setQueryData(queryKeys.cart, undefined)
  client.setQueryData(queryKeys.addresses, { items: [address], page: 0, size: 100, total: 1 })
  client.setQueryData(queryKeys.zones, { items: [], page: 0, size: 100, total: 0 })
  vi.spyOn(addressApi, 'setDefault').mockResolvedValue({ ...address, isDefault: true, version: 5 })
  vi.spyOn(addressApi, 'list').mockResolvedValue({ items: [{ ...address, isDefault: true, version: 5 }], page: 0, size: 100, total: 1 })
  renderApp(<AddressesPage />, client, ['/addresses'])
  fireEvent.click(screen.getByRole('button', { name: 'Make default' }))
  await waitFor(() => expect(addressApi.setDefault).toHaveBeenCalledWith('a1', 4))
  expect(await screen.findByText('Default address updated.')).toBeInTheDocument()
})

it('retries a zoned create as one write when the server rejects the zone', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  client.setQueryData(queryKeys.addresses, { items: [address], page: 0, size: 100, total: 1 })
  client.setQueryData(queryKeys.zones, {
    items: [{ id: 'zone-1', name: 'Downtown', cityName: 'Cairo' }], page: 0, size: 100, total: 1,
  })
  const zonedCreate = vi.spyOn(addressApi, 'createWithZone')
    .mockRejectedValueOnce(new Error('Zone rejected'))
    .mockResolvedValue({ ...address, deliveryZoneId: 'zone-1' })
  const create = vi.spyOn(addressApi, 'create')
  const setZone = vi.spyOn(addressApi, 'setZone')
  vi.spyOn(addressApi, 'list').mockResolvedValue({ items: [address], page: 0, size: 100, total: 1 })
  renderApp(<AddressesPage />, client, ['/addresses'])
  fireEvent.click(screen.getByRole('button', { name: 'Add address' }))
  fireEvent.change(screen.getByLabelText(/^Label/), { target: { value: 'Home' } })
  fireEvent.change(screen.getByLabelText(/^Street/), { target: { value: 'Tahrir Street' } })
  fireEvent.change(screen.getByLabelText(/^Building/), { target: { value: '12' } })
  fireEvent.change(screen.getByLabelText(/^City/), { target: { value: 'Cairo' } })
  fireEvent.change(screen.getByLabelText(/^Delivery zone/), { target: { value: 'zone-1' } })
  const submit = screen.getByRole('dialog').querySelector('button[type="submit"]')!
  fireEvent.click(submit)
  expect(await screen.findByText('The address could not be saved.')).toBeInTheDocument()
  fireEvent.click(submit)
  expect(await screen.findByText('Address saved successfully.')).toBeInTheDocument()
  expect(zonedCreate).toHaveBeenCalledTimes(2)
  expect(zonedCreate).toHaveBeenLastCalledWith(expect.objectContaining({ label: 'Home' }), 'zone-1')
  expect(create).not.toHaveBeenCalled()
  expect(setZone).not.toHaveBeenCalled()
  vi.restoreAllMocks()
})

it('returns focus to address and confirmation triggers after keyboard dismissal', () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  client.setQueryData(queryKeys.addresses, { items: [address], page: 0, size: 100, total: 1 })
  client.setQueryData(queryKeys.zones, { items: [], page: 0, size: 100, total: 0 })
  renderApp(<AddressesPage />, client, ['/addresses'])

  const edit = screen.getByRole('button', { name: 'Edit' })
  edit.focus()
  fireEvent.click(edit)
  const label = screen.getByLabelText('Label')
  expect(label).toHaveFocus()
  fireEvent.keyDown(label, { key: 'Escape' })
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(edit).toHaveFocus()

  const remove = screen.getByRole('button', { name: 'Delete' })
  remove.focus()
  fireEvent.click(remove)
  const cancel = screen.getByRole('button', { name: 'Cancel' })
  expect(cancel).toHaveFocus()
  fireEvent.keyDown(cancel, { key: 'Escape' })
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
  expect(remove).toHaveFocus()
})
