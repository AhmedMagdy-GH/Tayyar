import type { DriverFilters } from './contracts'

const lists = ['admin', 'drivers', 'list'] as const

export const driverKeys = {
  lists,
  list: (filters: DriverFilters) => [...lists, filters] as const,
  assignmentBranch: (restaurantId?: string, branchId?: string) => ['admin', 'assignment-branch', restaurantId, branchId] as const,
}
