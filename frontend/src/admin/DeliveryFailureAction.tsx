import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { adminApi } from '../api/admin'
import type { AdminOrder, AdminOrderDetails } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { driversApi } from './drivers/api'
import type { DeliveryFailureInput } from './drivers/contracts'
import { driverKeys } from './drivers/queryKeys'
import { Message, ReasonDialog, conflictMessage } from './shared'

export function DeliveryFailureAction({ order }: { order: AdminOrder }) {
  const client = useQueryClient()
  const orderKey = queryKeys.adminOrder(order.id)
  const [intent, setIntent] = useState<Pick<DeliveryFailureInput, 'orderVersion' | 'assignmentVersion'> | null>(null)
  const [notice, setNotice] = useState<{ text: string; success?: boolean } | null>(null)
  const [reloadRequired, setReloadRequired] = useState(false)
  const [reloading, setReloading] = useState(false)

  async function reload() {
    setReloading(true)
    try {
      const detail = await client.fetchQuery({ queryKey: orderKey, queryFn: () => adminApi.order(order.id), staleTime: 0, retry: false })
      setReloadRequired(false)
      return detail
    } catch {
      setReloadRequired(true)
    } finally {
      setReloading(false)
    }
  }

  function refreshLists() {
    void client.invalidateQueries({ queryKey: queryKeys.adminOrderLists })
    void client.invalidateQueries({ queryKey: driverKeys.lists })
  }

  const recovery = useMutation({
    mutationFn: (input: DeliveryFailureInput) => driversApi.reportFailure(order.id, input),
    onSuccess: (result) => {
      client.setQueryData<AdminOrderDetails>(orderKey, (detail) => {
        if (!detail || detail.order.assignment?.assignmentId !== result.assignmentId || !detail.order.payment) return detail
        return {
          ...detail,
          order: {
            ...detail.order,
            status: result.orderStatus,
            version: result.orderVersion,
            assignment: { ...detail.order.assignment, status: result.assignmentStatus, version: result.assignmentVersion },
            payment: { ...detail.order.payment, status: result.paymentStatus },
          },
        }
      })
      setNotice({ text: 'Delivery marked failed and uncollected cash voided.', success: true })
      void client.invalidateQueries({ queryKey: orderKey, exact: true })
      refreshLists()
      setIntent(null)
    },
    onError: async (error) => {
      const detail = await reload()
      if (detail?.order.status === 'DELIVERY_FAILED'
          && detail.order.assignment?.assignmentId === order.assignment?.assignmentId
          && detail.order.payment?.status === 'VOIDED') {
        setNotice({ text: 'The latest order shows delivery failed and uncollected cash voided.', success: true })
        refreshLists()
      } else {
        setNotice({ text: conflictMessage(error, 'Recovery could not be confirmed. Review the current order before trying again.') })
      }
      setIntent(null)
    },
  })

  const assignment = order.assignment
  const assignmentVersion = assignment?.version
  const eligible = assignment?.status === 'ACTIVE'
    && typeof assignmentVersion === 'number' && Number.isSafeInteger(assignmentVersion) && assignmentVersion >= 0
    && (order.status === 'READY_FOR_PICKUP' || order.status === 'OUT_FOR_DELIVERY')
    && order.payment?.method === 'CASH' && order.payment.status === 'PENDING'

  if (!eligible && !notice && !intent) return null
  return <section className="admin-section">
    <h2>Delivery recovery</h2>
    {eligible && !reloadRequired && <button type="button" disabled={recovery.isPending || reloading} onClick={() => {
      setNotice(null)
      setIntent({ orderVersion: order.version, assignmentVersion })
    }}>Report failed delivery</button>}
    {reloadRequired && <button type="button" disabled={reloading} onClick={() => void reload()}>
      {reloading ? 'Reloading…' : 'Reload order before retrying'}
    </button>}
    <Message success={notice?.success}>{notice?.text}</Message>
    {intent && <ReasonDialog
      title="Report failed delivery"
      description="This closes the assignment, makes the driver available, and voids uncollected cash."
      confirmLabel="Mark delivery failed"
      confirmStatement="I confirm the driver collected no cash."
      pending={recovery.isPending}
      onCancel={() => setIntent(null)}
      onConfirm={(reason) => recovery.mutate({ ...intent, reason, noCashCollected: true })}
    />}
  </section>
}
