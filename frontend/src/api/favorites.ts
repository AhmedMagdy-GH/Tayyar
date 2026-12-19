import type { Favorite, Page } from './contracts'
import { mutate, request } from './client'

export const favoriteApi = {
  list({ page = 0, size = 20 }: { page?: number; size?: number } = {}) {
    return request<Page<Favorite>>(`/favorites?page=${page}&size=${size}`)
  },
  membership(restaurantIds: string[]) {
    const params = new URLSearchParams()
    restaurantIds.forEach((id) => params.append('restaurantId', id))
    return request<{ savedRestaurantIds: string[] }>(`/favorites/membership?${params}`)
  },
  add(restaurantId: string) {
    return mutate<void>(`/favorites/${restaurantId}`, { method: 'PUT' })
  },
  remove(restaurantId: string) {
    return mutate<void>(`/favorites/${restaurantId}`, { method: 'DELETE' })
  },
}
