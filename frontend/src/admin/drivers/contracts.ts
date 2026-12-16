import type { DriverState } from '../../api/contracts'

export type DriverFilters = {
  accountStatus?: string
  state?: string
  page: number
  size?: number
}

export type AdminDriver = {
  driverId: string
  accountStatus: 'ACTIVE' | 'SUSPENDED'
  state: DriverState
  version: number
  activeAssignment: { assignmentId: string; orderId: string; status: string; assignedAt: string } | null
  createdAt: string
  updatedAt: string
}

export type ProvisionDriver = { userId: string }
export type AssignDriver = { orderId: string; driverId: string; orderVersion: number }

export type DeliveryFailureInput = {
  orderVersion: number
  assignmentVersion: number
  reason: string
  noCashCollected: true
}

export type DeliveryFailureReceipt = {
  orderId: string
  orderVersion: number
  orderStatus: 'DELIVERY_FAILED'
  assignmentId: string
  assignmentStatus: 'FAILED'
  assignmentVersion: number
  paymentStatus: 'VOIDED'
}

export type DriverProfile = { driverId: string; state: DriverState; version: number; updatedAt: string }

export type DriverAssignment = {
  assignmentId: string
  orderId: string
  driverId: string
  status: string
  version: number
  assignedAt: string
  completedAt: string | null
}
