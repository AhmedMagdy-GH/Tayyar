import { mutate, request } from '../api/client'
import type { Page } from '../api/contracts'

export type StaffInvitation = {
  id: string
  restaurantId: string
  email: string
  role: 'STAFF'
  branchIds: string[]
  state: 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED'
  deliveryState: 'PENDING' | 'SENT' | 'FAILED' | 'SIMULATED'
  createdAt: string
  expiresAt: string
}

const path = (restaurant: string) => `/restaurants/${restaurant}/staff/invitations`

export const staffInvitationsKey = (restaurant: string) => ['restaurant-operations', restaurant, 'staff-invitations'] as const

export const staffInvitationsApi = {
  list(restaurant: string, page: number) {
    return request<Page<StaffInvitation>>(`${path(restaurant)}?page=${page}&size=20`)
  },
  create(restaurant: string, email: string, branchIds: string[]) {
    return mutate<StaffInvitation>(path(restaurant), {
      method: 'POST', body: JSON.stringify({ email, role: 'STAFF', branchIds }),
    })
  },
  change(restaurant: string, invitation: string, action: 'resend' | 'revoke') {
    return mutate<StaffInvitation>(`${path(restaurant)}/${invitation}/${action}`, { method: 'POST' })
  },
  accept(token: string) {
    return mutate<{ restaurantId: string }>('/staff-invitations/acceptance', {
      method: 'POST', body: JSON.stringify({ token }),
    })
  },
}
