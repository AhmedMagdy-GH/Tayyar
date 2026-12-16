import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { queryKeys } from '../api/queryKeys'
import type { BranchProfileInput, ManagedBranch } from '../api/contracts'
import { ErrorState } from '../components/States'
import { useRestaurantContext } from './RestaurantContext'
import { MutationMessage, PageHeader, Panel, Status } from './shared'

const branchSchema = z.object({
  name: z.string().trim().min(1).max(120), addressLine1: z.string().trim().min(1).max(200), addressLine2: z.string().max(200),
  city: z.string().trim().min(1).max(100), region: z.string().max(100), postalCode: z.string().max(20), countryCode: z.string().regex(/^[A-Z]{2}$/),
  phone: z.string().refine((value) => !value || /^\+[1-9][0-9]{7,14}$/.test(value), 'Use international format, for example +201234567890'),
  latitude: z.string().refine((value) => !value || !Number.isNaN(Number(value)), 'Enter a valid latitude'), longitude: z.string().refine((value) => !value || !Number.isNaN(Number(value)), 'Enter a valid longitude'),
  timezone: z.string().trim().min(1).max(100), deliveryModel: z.enum(['RESTAURANT_DELIVERY', 'TAYYAR_DELIVERY']),
})
type BranchForm = z.infer<typeof branchSchema>
const emptyBranch: BranchForm = { name: '', addressLine1: '', addressLine2: '', city: '', region: '', postalCode: '', countryCode: 'EG', phone: '', latitude: '', longitude: '', timezone: 'Africa/Cairo', deliveryModel: 'TAYYAR_DELIVERY' }
const toProfile = (value: BranchForm): BranchProfileInput => ({ ...value, addressLine2: value.addressLine2 || null, region: value.region || null, postalCode: value.postalCode || null, phone: value.phone || null, latitude: value.latitude || null, longitude: value.longitude || null })
const decimalString = (value: string | number | null) => value == null ? '' : String(value)
const toForm = (branch: ManagedBranch): BranchForm => ({ ...branch.profile, addressLine2: branch.profile.addressLine2 ?? '', region: branch.profile.region ?? '', postalCode: branch.profile.postalCode ?? '', phone: branch.profile.phone ?? '', latitude: decimalString(branch.profile.latitude), longitude: decimalString(branch.profile.longitude) })

export function BranchesPage() {
  const { selected } = useRestaurantContext()
  const client = useQueryClient()
  const branches = useQuery({ queryKey: queryKeys.branches(selected.restaurantId), queryFn: () => restaurantOperationsApi.branches(selected.restaurantId) })
  const [editing, setEditing] = useState<ManagedBranch | null>(null)
  const [showForm, setShowForm] = useState(false)
  const { register, handleSubmit, reset, formState: { errors } } = useForm<BranchForm>({ resolver: zodResolver(branchSchema), defaultValues: emptyBranch })
  useEffect(() => reset(editing ? toForm(editing) : emptyBranch), [editing, reset])
  useEffect(() => { setEditing(null); setShowForm(false); reset(emptyBranch) }, [selected.restaurantId, reset])
  const save = useMutation({
    mutationFn: (values: BranchForm) => editing ? restaurantOperationsApi.updateBranch(selected.restaurantId, editing.id, toProfile(values), editing.version) : restaurantOperationsApi.createBranch(selected.restaurantId, toProfile(values)),
    onSuccess: () => { setShowForm(false); setEditing(null); void client.invalidateQueries({ queryKey: queryKeys.branches(selected.restaurantId) }); void client.invalidateQueries({ queryKey: queryKeys.restaurantContext }) },
    onError: async (error) => { if ((error as { status?: number }).status === 409 && editing) { const refreshed = await branches.refetch(); const authoritative = refreshed.data?.items.find((branch) => branch.id === editing.id) ?? null; setEditing(authoritative); if (!authoritative) setShowForm(false) } },
  })
  const operation = useMutation({ mutationFn: ({ branch, status, paused }: { branch: ManagedBranch; status: string; paused: boolean }) => restaurantOperationsApi.updateBranchOperation(selected.restaurantId, branch.id, status, paused, branch.version), onSuccess: () => void client.invalidateQueries({ queryKey: queryKeys.branches(selected.restaurantId) }), onError: (error) => { if ((error as { status?: number }).status === 409) void branches.refetch() } })
  return <><PageHeader eyebrow="Owner workspace" title="Branches" description="Manage branch profiles, delivery models, and live operating state." actions={<button className="primary-button" onClick={() => { setEditing(null); setShowForm((value) => !value) }}>{showForm ? 'Close editor' : 'Add branch'}</button>} />
    {showForm && <Panel title={editing ? `Edit ${editing.profile.name}` : 'New branch'}><form className="ops-form ops-form-grid" onSubmit={handleSubmit((values) => save.mutate(values))} noValidate>
      <label>Name<input {...register('name')} aria-invalid={Boolean(errors.name)} aria-describedby={errors.name ? 'branch-name-error' : undefined} /></label>{errors.name && <span id="branch-name-error" className="field-error">{errors.name.message}</span>}<label>Address line 1<input {...register('addressLine1')} aria-invalid={Boolean(errors.addressLine1)} aria-describedby={errors.addressLine1 ? 'branch-address-error' : undefined} /></label>{errors.addressLine1 && <span id="branch-address-error" className="field-error">{errors.addressLine1.message}</span>}<label>Address line 2<input {...register('addressLine2')} /></label><label>City<input {...register('city')} aria-invalid={Boolean(errors.city)} aria-describedby={errors.city ? 'branch-city-error' : undefined} /></label>{errors.city && <span id="branch-city-error" className="field-error">{errors.city.message}</span>}<label>Region<input {...register('region')} /></label><label>Postal code<input {...register('postalCode')} /></label><label>Country code<input maxLength={2} {...register('countryCode')} aria-invalid={Boolean(errors.countryCode)} /></label><label>Phone<input placeholder="+201234567890" {...register('phone')} aria-invalid={Boolean(errors.phone)} /></label><label>Latitude<input inputMode="decimal" {...register('latitude')} aria-invalid={Boolean(errors.latitude)} aria-describedby={errors.latitude ? 'branch-latitude-error' : undefined} /></label>{errors.latitude && <span id="branch-latitude-error" className="field-error">{errors.latitude.message}</span>}<label>Longitude<input inputMode="decimal" {...register('longitude')} aria-invalid={Boolean(errors.longitude)} aria-describedby={errors.longitude ? 'branch-longitude-error' : undefined} /></label>{errors.longitude && <span id="branch-longitude-error" className="field-error">{errors.longitude.message}</span>}<label>Timezone<input {...register('timezone')} /></label><label>Delivery model<select {...register('deliveryModel')}><option value="RESTAURANT_DELIVERY">Restaurant delivery</option><option value="TAYYAR_DELIVERY">Tayyar delivery</option></select></label>
      <MutationMessage error={save.error} success={save.isSuccess ? 'Branch saved.' : undefined} /><button className="primary-button form-wide" disabled={save.isPending || (Boolean(editing) && editing?.version == null)}>{save.isPending ? 'Saving…' : 'Save branch'}</button>
    </form></Panel>}
    {branches.isPending ? <Panel>Loading branches…</Panel> : branches.isError ? <ErrorState onRetry={() => void branches.refetch()} /> : <div className="ops-card-list">{branches.data.items.map((branch) => <Panel key={branch.id}><div className="branch-card-heading"><div><h2>{branch.profile.name}</h2><p>{branch.profile.addressLine1}, {branch.profile.city}</p></div><Status value={branch.paused ? 'PAUSED' : branch.status} /></div><dl className="compact-details"><div><dt>Delivery</dt><dd>{branch.profile.deliveryModel.replaceAll('_', ' ')}</dd></div><div><dt>Timezone</dt><dd>{branch.profile.timezone}</dd></div></dl><div className="ops-row-actions"><button onClick={() => { setEditing(branch); setShowForm(true) }}>Edit profile</button><button disabled={operation.isPending} onClick={() => operation.mutate({ branch, status: branch.status, paused: !branch.paused })}>{branch.paused ? 'Resume' : 'Pause'}</button><button disabled={operation.isPending} onClick={() => operation.mutate({ branch, status: branch.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE', paused: branch.paused })}>Set {branch.status === 'ACTIVE' ? 'inactive' : 'active'}</button></div>{operation.variables?.branch.id === branch.id && <MutationMessage error={operation.error} />}</Panel>)}</div>}
  </>
}
