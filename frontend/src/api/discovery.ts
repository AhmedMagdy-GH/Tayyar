import { request } from './client'
import type { Branch, Menu, Page, Restaurant, Zone } from './contracts'

function params(values: Record<string, string | number | boolean | undefined>) {
  const query = new URLSearchParams()
  Object.entries(values).forEach(([key, value]) => {
    if (value !== undefined && value !== '') query.set(key, String(value))
  })
  return query.toString()
}

export type RestaurantFilters = {
  query?: string
  zoneId?: string
  addressId?: string
  page?: number
  size?: number
  openNow?: boolean
}

export class MenuVersionChanged extends Error {}

export const discoveryApi = {
  restaurants(filters: RestaurantFilters = {}) {
    return request<Page<Restaurant>>(`/discovery/restaurants?${params({ page: 0, size: 20, ...filters })}`)
  },
  restaurant(id: string) {
    return request<Restaurant>(`/discovery/restaurants/${id}`)
  },
  branches(restaurantId: string, location: { zoneId?: string; addressId?: string; page?: number } = {}) {
    return request<Page<Branch>>(
      `/discovery/restaurants/${restaurantId}/branches?${params({ page: 0, size: 20, ...location })}`,
    )
  },
  async menu(restaurantId: string, branchId: string, options: {
    page?: number; itemPage?: number; categoryId?: string; expectedVersion?: number
  } = {}) {
    const { expectedVersion, ...paging } = options
    const menu = await request<Menu>(
      `/discovery/restaurants/${restaurantId}/branches/${branchId}/menu?${params({
        page: 0,
        size: 20,
        itemPage: 0,
        itemSize: 20,
        availableOnly: false,
        ...paging,
      })}`,
    )
    if (expectedVersion !== undefined && menu.version !== expectedVersion) throw new MenuVersionChanged()
    return menu
  },
  zones(page = 0) {
    return request<Page<Zone>>(`/discovery/delivery-zones?${params({ page, size: 100 })}`)
  },
  selectedZones(ids: string[]) {
    const selection = new URLSearchParams()
    ids.forEach((id) => selection.append('zoneId', id))
    return request<Zone[]>(`/discovery/delivery-zones/selection?${selection}`)
  },
}
