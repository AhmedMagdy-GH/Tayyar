import type { OrderStatus } from '../api/contracts'

export const orderStatuses = {
  PENDING_PAYMENT: { label: 'Pending payment', tone: 'active' },
  PLACED: { label: 'Placed', tone: 'active' },
  ACCEPTED: { label: 'Accepted', tone: 'active' },
  PREPARING: { label: 'Preparing', tone: 'active' },
  READY_FOR_PICKUP: { label: 'Ready for pickup', tone: 'active' },
  OUT_FOR_DELIVERY: { label: 'Out for delivery', tone: 'active' },
  DELIVERED: { label: 'Delivered', tone: 'done' },
  DELIVERY_FAILED: { label: 'Delivery failed', tone: 'failed' },
  PAYMENT_FAILED: { label: 'Payment failed', tone: 'failed' },
  REJECTED: { label: 'Rejected', tone: 'failed' },
  CANCELLED: { label: 'Cancelled', tone: 'failed' },
} satisfies Record<OrderStatus, { label: string; tone: 'active' | 'done' | 'failed' }>

export const statusLabel = (status: OrderStatus) => orderStatuses[status].label
export const isTerminalOrderStatus = (status: OrderStatus) => orderStatuses[status].tone !== 'active'
