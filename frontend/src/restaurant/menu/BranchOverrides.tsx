import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { ErrorState } from '../../components/States'
import { formatMoney } from '../../utils/money'
import { useRestaurantContext } from '../RestaurantContext'
import { MutationMessage, Panel } from '../shared'
import { menuApi } from './api'
import { MenuPager } from './MenuPager'
import { menuKeys, refreshMenu } from './queryKeys'

export function BranchOverrides() {
  const { selected } = useRestaurantContext()
  const [preferredBranchId, setPreferredBranchId] = useState('')
  const branchId = selected.branches.find(({ branchId }) => branchId === preferredBranchId)?.branchId
    ?? selected.branches[0]?.branchId
  return (
    <Panel title="Branch overrides" actions={
      <select aria-label="Override branch" value={branchId ?? ''} onChange={(event) => setPreferredBranchId(event.target.value)}>
        {selected.branches.map((branch) => <option key={branch.branchId} value={branch.branchId}>{branch.branchName}</option>)}
      </select>
    }>
      {branchId ? <OverrideItems key={branchId} branchId={branchId} /> : <p>Add a branch to manage overrides.</p>}
    </Panel>
  )
}

type OverrideDraft = { id: string; price: string; available: string; version: number }

function OverrideItems({ branchId }: { branchId: string }) {
  const { selected: { restaurantId } } = useRestaurantContext()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<OverrideDraft | null>(null)
  const effective = useQuery({
    queryKey: menuKeys.branchOverridePage(restaurantId, branchId, page),
    queryFn: () => menuApi.effectiveItems(restaurantId, branchId, page),
  })
  const refresh = () => refreshMenu(client, restaurantId)
  const save = useMutation({
    mutationFn: (draft: OverrideDraft) => menuApi.setOverride(restaurantId, branchId, draft.id, {
      price: draft.price || null,
      available: draft.available === '' ? null : draft.available === 'true',
      version: draft.version,
    }),
    onSuccess: async () => {
      setEditing(null)
      await refresh()
    },
    onError: async (error, draft) => {
      if (error instanceof ApiError && error.status === 409) {
        const { data } = await effective.refetch()
        setEditing((current) => current?.id === draft.id && data?.items.some((item) => item.id === draft.id)
          ? { ...current, version: data.version } : null)
      }
    },
  })
  const remove = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) =>
      menuApi.removeOverride(restaurantId, branchId, id, version),
    onSuccess: async (_, { id }) => {
      setEditing((current) => current?.id === id ? null : current)
      await refresh()
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return effective.refetch()
    },
  })

  if (effective.isPending) return <p role="status">Loading branch items…</p>
  if (effective.isError) return <ErrorState title="Branch items could not be loaded" onRetry={() => void effective.refetch()} />
  const data = effective.data
  const pending = save.isPending || remove.isPending

  return (
    <>
      <MutationMessage error={remove.error} />
      <div className="menu-items">
        {data.items.length === 0 && <p>This branch has no menu items.</p>}
        {data.items.map((item) => (
          <article key={item.id}>
            <div>
              <h3>{item.name}</h3>
              <p>Restaurant default: {formatMoney(item.basePrice)} · {item.baseAvailable ? 'available' : 'unavailable'}</p>
              <p>Branch override: {item.priceOverride == null ? 'No price override' : formatMoney(item.priceOverride)} · {item.availabilityOverride == null ? 'No availability override' : item.availabilityOverride ? 'available' : 'unavailable'}</p>
            </div>
            <div>
              <strong>Effective: {formatMoney(item.effectivePrice)}</strong>
              <div className="ops-row-actions">
                <button disabled={pending} onClick={() => {
                  save.reset()
                  setEditing({
                    id: item.id,
                    price: item.priceOverride == null ? '' : String(item.priceOverride),
                    available: item.availabilityOverride == null ? '' : String(item.availabilityOverride),
                    version: data.version,
                  })
                }}>Edit override</button>
                {(item.priceOverride != null || item.availabilityOverride != null) &&
                  <button disabled={pending} onClick={() => remove.mutate({ id: item.id, version: data.version })}>Reset</button>}
              </div>
            </div>
          </article>
        ))}
        <MenuPager data={data} onPage={(next) => { setEditing(null); setPage(next) }} />
      </div>
      {editing && (
        <form className="inline-editor" onSubmit={(event) => { event.preventDefault(); save.mutate(editing) }}>
          <label>Branch price (EGP)
            <input inputMode="decimal" value={editing.price} onChange={(event) => setEditing({ ...editing, price: event.target.value })} />
          </label>
          <label>Branch availability
            <select value={editing.available} onChange={(event) => setEditing({ ...editing, available: event.target.value })}>
              <option value="">Use default</option><option value="true">Available</option><option value="false">Unavailable</option>
            </select>
          </label>
          <MutationMessage error={save.error} />
          <button className="primary-button" disabled={pending}>Save override</button>
          <button type="button" disabled={pending} onClick={() => setEditing(null)}>Cancel</button>
        </form>
      )}
    </>
  )
}
