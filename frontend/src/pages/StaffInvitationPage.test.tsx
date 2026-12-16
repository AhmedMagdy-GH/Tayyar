import { fireEvent, screen } from '@testing-library/react'
import { vi } from 'vitest'
import type { CurrentUser } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { App } from '../app/App'
import { staffInvitationsApi } from '../restaurant/staffInvitationsApi'
import { renderApp, testClient } from '../test/helpers'

const user: CurrentUser = {
  id: 'invited', fullName: 'Invited User', email: 'invited@example.com', phone: null, status: 'ACTIVE',
  emailVerified: false, roles: ['CUSTOMER'],
}
const token = 'a'.repeat(43)
const invitation = `/staff-invitation#token=${token}`
afterEach(() => vi.restoreAllMocks())

it('requires an explicit acceptance after sign-in and moves to fresh sign-in after success', async () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, user)
  const accept = vi.spyOn(staffInvitationsApi, 'accept').mockResolvedValue({ restaurantId: 'r1' })
  renderApp(<App />, client, [invitation])
  expect(accept).not.toHaveBeenCalled()
  fireEvent.click(await screen.findByRole('button', { name: 'Accept staff invitation' }))
  expect(await screen.findByText('Invitation accepted. Sign in to open the restaurant workspace.')).toBeInTheDocument()
  expect(accept).toHaveBeenCalledExactlyOnceWith(token)
})

it('offers sign-in and registration without submitting a link for an anonymous visit', () => {
  const client = testClient()
  client.setQueryData(queryKeys.currentUser, null)
  const accept = vi.spyOn(staffInvitationsApi, 'accept')
  renderApp(<App />, client, [invitation])
  expect(screen.getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login')
  expect(screen.getByRole('link', { name: 'Create an account' })).toHaveAttribute('href', '/register')
  expect(accept).not.toHaveBeenCalled()
})
