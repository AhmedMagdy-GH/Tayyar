import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { adminApi } from '../../api/admin'
import { ApiError } from '../../api/client'
import type { AdminOrder, Page } from '../../api/contracts'
import { queryKeys } from '../../api/queryKeys'
import { nextPage } from '../../utils/pagination'
import { conflictMessage, Message, shortId } from '../shared'
import { driversApi } from './api'
import type { AssignDriver } from './contracts'
import { driverKeys } from './queryKeys'

const id = z.string().uuid('Select a valid record.')
const schema = z.object({ orderId: id, driverId: id })
type AssignmentFields = z.infer<typeof schema>

const eligible = (order: AdminOrder) => order.status === 'READY_FOR_PICKUP' && order.assignment == null

export function DriverAssignmentForm() {
  const client = useQueryClient()
  const [selectedOrder, setSelectedOrder] = useState<AdminOrder | null>(null)
  const [orderPage, setOrderPage] = useState(0)
  const [driverPage, setDriverPage] = useState(0)
  const [failure, setFailure] = useState('')
  const [refreshFailed, setRefreshFailed] = useState(false)
  const [reloading, setReloading] = useState(false)
  const orderFilters = { status: 'READY_FOR_PICKUP', page: orderPage, size: 20 }
  const driverFilters = { state: 'AVAILABLE', accountStatus: 'ACTIVE', page: driverPage, size: 20 }
  const orders = useQuery({ queryKey: queryKeys.adminOrders(orderFilters), queryFn: () => adminApi.orders(orderFilters), retry: false })
  const drivers = useQuery({ queryKey: driverKeys.list(driverFilters), queryFn: () => driversApi.list(driverFilters), retry: false })
  const branch = useQuery({
    queryKey: driverKeys.assignmentBranch(selectedOrder?.restaurantId, selectedOrder?.branchId),
    queryFn: () => adminApi.branch(selectedOrder!.restaurantId, selectedOrder!.branchId),
    enabled: selectedOrder !== null,
    retry: false,
  })
  const { handleSubmit, register, reset, setValue, formState: { errors } } = useForm<AssignmentFields>({
    resolver: zodResolver(schema), defaultValues: { orderId: '', driverId: '' },
  })

  function clearOrder() {
    setSelectedOrder(null)
    setValue('orderId', '')
  }

  async function reloadChoices() {
    setReloading(true)
    const results = await Promise.allSettled([orders.refetch({ throwOnError: true }), drivers.refetch({ throwOnError: true })])
    setRefreshFailed(results.some((result) => result.status === 'rejected'))
    setReloading(false)
  }

  const assign = useMutation({
    mutationFn: (input: AssignDriver) => driversApi.assign(input),
    onMutate: () => {
      setFailure('')
      setRefreshFailed(false)
    },
    onSuccess: async (_, input) => {
      reset()
      setSelectedOrder(null)
      await Promise.all([
        client.invalidateQueries({ queryKey: queryKeys.adminOrderLists }),
        client.invalidateQueries({ queryKey: queryKeys.adminOrder(input.orderId) }),
        client.invalidateQueries({ queryKey: driverKeys.lists }),
      ])
    },
    onError: async (error, input) => {
      setFailure(conflictMessage(error, 'The delivery could not be assigned.'))
      if (!(error instanceof ApiError) || error.status !== 409) return
      setValue('driverId', '')

      const [detail, orderList, driverList] = await Promise.allSettled([
        adminApi.order(input.orderId),
        client.refetchQueries({ queryKey: queryKeys.adminOrderLists }, { throwOnError: true }),
        client.refetchQueries({ queryKey: driverKeys.lists }, { throwOnError: true }),
      ])
      if (detail.status === 'fulfilled') client.setQueryData(queryKeys.adminOrder(input.orderId), detail.value)
      if (detail.status === 'fulfilled' && orderList.status === 'fulfilled' && driverList.status === 'fulfilled') {
        if (eligible(detail.value.order)) setSelectedOrder(detail.value.order)
        else clearOrder()
      } else {
        clearOrder()
        setRefreshFailed(true)
      }
    },
  })

  const orderField = register('orderId')
  const eligibleOrders = orders.data?.items.filter(eligible) ?? []
  const platformEligible = branch.isSuccess && branch.data.profile.deliveryModel === 'TAYYAR_DELIVERY'
  const busy = assign.isPending || reloading
  const canAssign = !busy && !refreshFailed && platformEligible && selectedOrder?.version != null

  return (
    <form className="admin-form-card" noValidate onSubmit={handleSubmit((fields) => {
      if (canAssign && selectedOrder && fields.orderId === selectedOrder.id) {
        assign.mutate({ ...fields, orderVersion: selectedOrder.version })
      }
    })}>
      <h2>Assign delivery</h2>
      <p>Select an order ready for pickup and an available driver.</p>
      <label>Order
        <select {...orderField} disabled={busy || refreshFailed} aria-invalid={Boolean(errors.orderId)}
          aria-describedby={errors.orderId ? 'assignment-order-error' : undefined}
          onChange={(event) => {
            void orderField.onChange(event)
            setSelectedOrder(eligibleOrders.find((order) => order.id === event.target.value) ?? null)
          }}>
          <option value="">Select an Order</option>
          {eligibleOrders.map((order) => <option key={order.id} value={order.id}>{shortId(order.id)} · {order.restaurantName} · v{order.version}</option>)}
        </select>
      </label>
      {errors.orderId && <span id="assignment-order-error" className="field-error">{errors.orderId.message}</span>}
      {orders.isError && <Message>Eligible orders could not be loaded.</Message>}
      <ChoicePages kind="Order" label="eligible Orders" data={orders.data} page={orderPage} disabled={busy || refreshFailed}
        onChange={(value) => { setOrderPage(value); clearOrder() }} />
      {branch.isPending && selectedOrder && <small>Checking delivery model…</small>}
      {branch.isError && <Message>Could not verify delivery model. <button type="button" onClick={() => void branch.refetch()}>Retry</button></Message>}
      {branch.isSuccess && <Message success={platformEligible}>
        {platformEligible ? 'Platform delivery confirmed.' : 'This Order uses restaurant delivery and cannot be assigned.'}
      </Message>}

      <label>Available Driver
        <select {...register('driverId')} disabled={busy || refreshFailed} aria-invalid={Boolean(errors.driverId)}
          aria-describedby={errors.driverId ? 'assignment-driver-error' : undefined}>
          <option value="">Select a Driver</option>
          {drivers.data?.items.map((driver) => <option key={driver.driverId} value={driver.driverId}>{shortId(driver.driverId)}</option>)}
        </select>
      </label>
      {errors.driverId && <span id="assignment-driver-error" className="field-error">{errors.driverId.message}</span>}
      {drivers.isError && <Message>Available drivers could not be loaded.</Message>}
      <ChoicePages kind="Driver" label="available Drivers" data={drivers.data} page={driverPage} disabled={busy || refreshFailed}
        onChange={(value) => { setDriverPage(value); setValue('driverId', '') }} />
      <button className="admin-primary" disabled={!canAssign}>Assign Driver</button>
      {failure && <Message>{failure}</Message>}
      {refreshFailed && <Message>Assignment choices could not be refreshed.</Message>}
      {(refreshFailed || orders.isError || drivers.isError) && (
        <button type="button" disabled={busy} onClick={() => void reloadChoices()}>Reload assignment choices</button>
      )}
      {assign.isSuccess && <Message success>Driver assigned after server confirmation.</Message>}
    </form>
  )
}

function ChoicePages({ kind, label, data, page, disabled, onChange }: {
  kind: string; label: string; data?: Page<unknown>; page: number; disabled: boolean; onChange: (page: number) => void
}) {
  const next = data && nextPage(data)
  return (
    <div className="admin-pager" aria-label={`${label} pages`}>
      <button type="button" aria-label={`Previous ${label}`} disabled={disabled || page === 0}
        onClick={() => onChange(page - 1)}>Previous</button>
      <span>{kind} page {page + 1}</span>
      <button type="button" aria-label={`Next ${label}`} disabled={disabled || next === undefined}
        onClick={() => { if (next !== undefined) onChange(next) }}>Next</button>
    </div>
  )
}
