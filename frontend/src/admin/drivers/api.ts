import { mutate, request } from '../../api/client'
import type { Page } from '../../api/contracts'
import type { AdminDriver, AssignDriver, DeliveryFailureInput, DeliveryFailureReceipt, DriverAssignment, DriverFilters, DriverProfile, ProvisionDriver } from './contracts'

export const driversApi = {
  list({ page, size = 20, accountStatus, state }: DriverFilters) {
    const filters = new URLSearchParams({ page: String(page), size: String(size) })
    if (accountStatus) filters.set('accountStatus', accountStatus)
    if (state) filters.set('state', state)
    return request<Page<AdminDriver>>(`/admin/drivers?${filters}`)
  },

  provision(input: ProvisionDriver) {
    return mutate<DriverProfile>('/admin/drivers', { method: 'POST', body: JSON.stringify(input) })
  },

  reportFailure(orderId: string, input: DeliveryFailureInput) {
    return mutate<DeliveryFailureReceipt>('/admin/delivery-assignments/orders/' + orderId + '/fail', {
      method: 'POST', body: JSON.stringify(input),
    })
  },

  assign(input: AssignDriver) {
    return mutate<DriverAssignment>('/admin/delivery-assignments', { method: 'POST', body: JSON.stringify(input) })
  },
}
