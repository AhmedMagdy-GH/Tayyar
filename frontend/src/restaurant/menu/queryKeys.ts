import type { QueryClient } from '@tanstack/react-query'

const menu = (restaurantId: string) => ['restaurant-operations', restaurantId, 'menu'] as const

export const menuKeys = {
  menu,
  categories: (restaurantId: string) => [...menu(restaurantId), 'categories'] as const,
  category: (restaurantId: string, categoryId: string | null) => [...menu(restaurantId), 'category', categoryId] as const,
  item: (restaurantId: string, itemId: string | null) => [...menu(restaurantId), 'item', itemId] as const,
  itemPage: (restaurantId: string, categoryId: string, page: number) =>
    [...menu(restaurantId), 'items', categoryId, page] as const,
  branchOverridePage: (restaurantId: string, branchId: string, page: number) =>
    [...menu(restaurantId), 'branch-overrides', branchId, page] as const,
}

// The backend uses one version for categories, items, and branch overrides.
export function refreshMenu(client: QueryClient, restaurantId: string) {
  return client.invalidateQueries({ queryKey: menu(restaurantId) })
}
