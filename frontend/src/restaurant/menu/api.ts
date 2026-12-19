import { mutate, request } from '../../api/client'
import type { EffectiveItem, ManagedCategory, ManagedItem, ManagedMenu, Snapshot, VersionedPage } from './contracts'

const json = (value: unknown) => JSON.stringify(value)
const page = '?page=0&size=100'

export const menuApi = {
  menu: (restaurantId: string) => request<ManagedMenu>(`/restaurants/${restaurantId}/menu`),
  createMenu: (restaurantId: string, name: string) => mutate<ManagedMenu>(`/restaurants/${restaurantId}/menu`, { method: 'POST', body: json({ name }) }),
  updateMenu: (restaurantId: string, input: { name: string; active: boolean; version: number }) => mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu`, { method: 'PUT', body: json(input) }),
  categories: (restaurantId: string) => request<VersionedPage<ManagedCategory>>(`/restaurants/${restaurantId}/menu/categories${page}`),
  createCategory: (restaurantId: string, input: { name: string; description: string; version: number }) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/categories`, { method: 'POST', body: json(input) }),
  category: (restaurantId: string, categoryId: string) => request<Snapshot<ManagedCategory>>(`/restaurants/${restaurantId}/menu/categories/${categoryId}`),
  updateCategory: (restaurantId: string, categoryId: string, input: { name: string; description: string; active: boolean; version: number }) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/categories/${categoryId}`, { method: 'PUT', body: json(input) }),
  reorderCategories: (restaurantId: string, ids: string[], version: number) => mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/categories/order`, { method: 'PUT', body: json({ ids, version }) }),
  items: (restaurantId: string, categoryId: string, pageNumber = 0) =>
    request<VersionedPage<ManagedItem>>(`/restaurants/${restaurantId}/menu/categories/${categoryId}/items?page=${pageNumber}&size=100`),
  createItem: (restaurantId: string, categoryId: string, input: { name: string; description: string; basePrice: string; available: boolean; version: number }) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/categories/${categoryId}/items`, { method: 'POST', body: json(input) }),
  item: (restaurantId: string, itemId: string) => request<Snapshot<ManagedItem>>(`/restaurants/${restaurantId}/menu/items/${itemId}`),
  updateItem: (restaurantId: string, itemId: string, input: { name: string; description: string; basePrice: string; available: boolean; active: boolean; version: number }) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/items/${itemId}`, { method: 'PUT', body: json(input) }),
  moveItem: (restaurantId: string, categoryId: string, itemId: string, direction: 'UP' | 'DOWN', version: number) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/menu/categories/${categoryId}/items/${itemId}/position`, { method: 'PUT', body: json({ direction, version }) }),
  effectiveItems: (restaurantId: string, branchId: string, pageNumber = 0) =>
    request<VersionedPage<EffectiveItem>>(`/restaurants/${restaurantId}/branches/${branchId}/menu/items?page=${pageNumber}&size=100`),
  setOverride: (restaurantId: string, branchId: string, itemId: string, input: { available: boolean | null; price: string | null; version: number }) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/branches/${branchId}/menu/items/${itemId}/override`, { method: 'PUT', body: json(input) }),
  removeOverride: (restaurantId: string, branchId: string, itemId: string, version: number) =>
    mutate<{ id: string; version: number }>(`/restaurants/${restaurantId}/branches/${branchId}/menu/items/${itemId}/override`, { method: 'DELETE', body: json({ version }) }),
}
