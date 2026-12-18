import type { DecimalJson, Page } from '../../api/contracts'

export type ManagedMenu = {
  id: string
  restaurantId: string
  name: string
  active: boolean
  currency: string
  version: number
  createdAt: string
  updatedAt: string
}

export type ManagedCategory = { id: string; name: string; description: string | null; active: boolean; position: number }
export type ManagedItem = { id: string; categoryId: string; name: string; description: string | null; basePrice: DecimalJson; active: boolean; available: boolean; position: number }
export type EffectiveItem = Pick<ManagedItem, 'id' | 'categoryId' | 'name' | 'description' | 'basePrice'> & {
  baseAvailable: boolean
  priceOverride: DecimalJson | null
  availabilityOverride: boolean | null
  effectivePrice: DecimalJson
  effectiveAvailable: boolean
  currency: string
}
export type VersionedPage<T> = Page<T> & { version: number }
export type Snapshot<T> = { data: T; version: number }
