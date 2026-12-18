import { Check, Circle, CircleX, Clock3 } from 'lucide-react'
import type { OrderHistoryEntry, OrderStatus } from '../api/contracts'
import { orderStatuses, statusLabel } from '../utils/orderStatus'

const active: OrderStatus[] = ['PLACED', 'ACCEPTED', 'PREPARING', 'READY_FOR_PICKUP', 'OUT_FOR_DELIVERY', 'DELIVERED']

export function StatusBadge({ status }: { status: OrderStatus }) {
  const { label, tone } = orderStatuses[status]
  const Icon = tone === 'failed' ? CircleX : tone === 'done' ? Check : Clock3
  return <span className={`order-status order-status--${tone}`}><Icon size={13} />{label}</span>
}

export function OrderTimeline({ status, history }: { status: OrderStatus; history: OrderHistoryEntry[] }) {
  if (orderStatuses[status].tone === 'failed') {
    const event = [...history].reverse().find((entry) => entry.newStatus === status)
    return <div className="order-terminal" role="status"><CircleX size={22} /><div><strong>{statusLabel(status)}</strong><p>This order ended at this state{event?.reason ? `: ${event.reason}` : '.'}</p></div></div>
  }
  const reached = new Set(history.map((entry) => entry.newStatus))
  reached.add(status)
  return <ol className="order-timeline" aria-label={`Order progress. Current status: ${statusLabel(status)}`}>
    {active.map((step, index) => { const done = reached.has(step) || active.indexOf(status) >= index; const current = step === status; return <li key={step} className={done ? 'is-done' : ''} aria-current={current ? 'step' : undefined}><span>{done ? <Check size={14} /> : <Circle size={13} />}</span><div><strong>{statusLabel(step)}</strong>{current && <small>Current status</small>}</div></li> })}
  </ol>
}
