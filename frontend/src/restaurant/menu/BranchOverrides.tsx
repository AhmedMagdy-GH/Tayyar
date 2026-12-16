import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { ErrorState } from '../../components/States'
import { formatMoney } from '../../utils/money'
import { useRestaurantContext } from '../RestaurantContext'
import { MutationMessage, Panel } from '../shared'
import { menuApi } from './api'
import type { EffectiveItem } from './contracts'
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

type OverrideValues = { price: string; available: string }
type OverrideField = keyof OverrideValues
type OverrideDraft = {
  id: string
  version: number
  base: OverrideValues
  values: OverrideValues
  conflicts: OverrideField[]
  needsReload: boolean
}

const fields = ['price', 'available'] as const
const fieldNames = { price: 'price', available: 'availability' }

function overrideValues(item: EffectiveItem): OverrideValues {
  return {
    price: item.priceOverride == null ? '' : String(item.priceOverride),
    available: item.availabilityOverride == null ? '' : String(item.availabilityOverride),
  }
}

function reconcileOverride(draft: OverrideDraft, latest: OverrideValues, version: number): OverrideDraft {
  const values = { ...draft.values }
  const conflicts: OverrideField[] = []
  for (const field of fields) {
    const original = draft.base[field]
    const edited = draft.values[field]
    const remote = latest[field]
    if (edited === original) values[field] = remote
    else if (remote !== original && remote !== edited) conflicts.push(field)
  }
  return { ...draft, base: latest, values, version, conflicts, needsReload: false }
}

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
  async function reloadDraft(draft: OverrideDraft) {
    const result = await effective.refetch()
    const latest = result.isSuccess ? result.data : undefined
    const item = latest?.items.find(({ id }) => id === draft.id)
    setEditing((current) => {
      if (current?.id !== draft.id) return current
      return latest && item
        ? reconcileOverride(current, overrideValues(item), latest.version)
        : { ...current, needsReload: true }
    })
  }
  const save = useMutation({
    mutationFn: (draft: OverrideDraft) => menuApi.setOverride(restaurantId, branchId, draft.id, {
      price: draft.values.price || null,
      available: draft.values.available === '' ? null : draft.values.available === 'true',
      version: draft.version,
    }),
    onSuccess: async () => {
      setEditing(null)
      await refresh()
    },
    onError: async (error, draft) => {
      if (error instanceof ApiError && error.status === 409) await reloadDraft(draft)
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
  if (!effective.data) return <ErrorState title="Branch items could not be loaded" onRetry={() => void effective.refetch()} />
  const data = effective.data
  const pending = save.isPending || remove.isPending
  const editDisabled = pending || effective.isFetching
  const setField = (field: OverrideField, value: string) => setEditing((current) => current && ({
    ...current, values: { ...current.values, [field]: value },
  }))
  const resolveConflict = (field: OverrideField, keepDraft: boolean) => setEditing((current) => current && ({
    ...current,
    values: { ...current.values, [field]: keepDraft ? current.values[field] : current.base[field] },
    conflicts: current.conflicts.filter((entry) => entry !== field),
  }))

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
                  const base = overrideValues(item)
                  setEditing({
                    id: item.id, version: data.version, base, values: base, conflicts: [], needsReload: false,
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
        <form className="inline-editor" onSubmit={(event) => {
          event.preventDefault()
          if (!editDisabled && !editing.needsReload && !editing.conflicts.length) save.mutate(editing)
        }}>
          <label>Branch price (EGP)
            <input inputMode="decimal" value={editing.values.price} disabled={editDisabled}
              onChange={(event) => setField('price', event.target.value)} />
          </label>
          <label>Branch availability
            <select value={editing.values.available} disabled={editDisabled}
              onChange={(event) => setField('available', event.target.value)}>
              <option value="">Use default</option><option value="true">Available</option><option value="false">Unavailable</option>
            </select>
          </label>
          {editing.needsReload ? (
            <>
              <p role="alert">The latest override is unavailable. Reload before saving this draft.</p>
              <button type="button" disabled={editDisabled} onClick={() => void reloadDraft(editing)}>Reload override</button>
            </>
          ) : editing.conflicts.map((field) => (
            <div key={field}>
              <p role="alert">Another editor changed the {fieldNames[field]}. Choose the current value or keep yours.</p>
              <button type="button" disabled={editDisabled} onClick={() => resolveConflict(field, false)}>Use current {fieldNames[field]}</button>
              <button type="button" disabled={editDisabled} onClick={() => resolveConflict(field, true)}>Keep my {fieldNames[field]}</button>
            </div>
          ))}
          {save.error instanceof ApiError && save.error.status === 409 ? (
            !editing.needsReload && !editing.conflicts.length &&
              <p role="status">Review the latest override before saving again.</p>
          ) : <MutationMessage error={save.error} />}
          <button className="primary-button" disabled={editDisabled || editing.needsReload || editing.conflicts.length > 0}>Save override</button>
          <button type="button" disabled={pending} onClick={() => setEditing(null)}>Cancel</button>
        </form>
      )}
    </>
  )
}
