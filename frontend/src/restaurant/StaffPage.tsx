import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { safeErrorMessage } from '../api/errors'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { queryKeys } from '../api/queryKeys'
import type { ManagedBranch, Page, RestaurantStaff } from '../api/contracts'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { ErrorState } from '../components/States'
import { useRestaurantContext } from './RestaurantContext'
import { StaffInvitationsPanel } from './StaffInvitationsPanel'
import { formatDateTime, MutationMessage, PageHeader, Panel, Status } from './shared'

const pageSize = 20

function StaffPager({ name, page, disabled, onChange }: {
  name: 'staff' | 'branch', page: Page<unknown>, disabled: boolean, onChange: (index: number) => void
}) {
  const last = Math.max(0, Math.ceil(page.total / page.size) - 1)
  if (last === 0) return null
  return <nav className="pagination" aria-label={name + ' pages'}>
    <button disabled={disabled || page.page === 0} onClick={() => onChange(page.page - 1)}>Previous {name} page</button>
    <span aria-live="polite">Page {page.page + 1} of {last + 1}</span>
    <button disabled={disabled || page.page >= last} onClick={() => onChange(page.page + 1)}>Next {name} page</button>
  </nav>
}

export function StaffManagementPage() {
  const { selected } = useRestaurantContext()
  const restaurantId = selected.restaurantId
  const client = useQueryClient()
  const [staffPage, setStaffPage] = useState(0)
  const [branchPage, setBranchPage] = useState(0)
  const [removing, setRemoving] = useState<RestaurantStaff | null>(null)
  const staff = useQuery({
    queryKey: queryKeys.staffPage(restaurantId, staffPage, pageSize),
    queryFn: () => restaurantOperationsApi.staff(restaurantId, staffPage, pageSize),
  })
  const branches = useQuery({
    queryKey: queryKeys.branchPage(restaurantId, branchPage, pageSize),
    queryFn: () => restaurantOperationsApi.branches(restaurantId, branchPage, pageSize),
  })

  useEffect(() => {
    const page = staff.data
    if (page) setStaffPage((current) => Math.min(current, Math.max(0, Math.ceil(page.total / page.size) - 1)))
  }, [staff.data])
  useEffect(() => {
    const page = branches.data
    if (page) setBranchPage((current) => Math.min(current, Math.max(0, Math.ceil(page.total / page.size) - 1)))
  }, [branches.data])

  const remove = useMutation({
    mutationFn: (member: RestaurantStaff) => restaurantOperationsApi.removeStaff(restaurantId, member.userId),
    onSuccess: async () => {
      setRemoving(null)
      await client.invalidateQueries({ queryKey: queryKeys.staff(restaurantId) })
    },
  })
  const assignment = useMutation({
    mutationFn: ({ member, branch, assigned }: { member: RestaurantStaff; branch: ManagedBranch; assigned: boolean }) =>
      assigned ? restaurantOperationsApi.unassignStaff(restaurantId, branch.id, member.userId, branch.version)
        : restaurantOperationsApi.assignStaff(restaurantId, branch.id, member.userId, branch.version),
    onSuccess: async () => {
      await Promise.all([
        client.invalidateQueries({ queryKey: queryKeys.staff(restaurantId) }),
        client.invalidateQueries({ queryKey: queryKeys.branches(restaurantId) }),
      ])
    },
    onError: async (error) => {
      if ((error as { status?: number }).status === 409) await Promise.all([staff.refetch(), branches.refetch()])
    },
  })
  const busy = assignment.isPending || remove.isPending

  return <>
    <PageHeader eyebrow="Owner workspace" title="Restaurant staff" description="Membership grants access to this restaurant only; branch assignments define where Staff can operate." />
    <StaffInvitationsPanel key={restaurantId} />
    {branches.isError && <ErrorState title="Branch assignments unavailable" onRetry={() => void branches.refetch()} />}
    {branches.isPending && <Panel>Loading branches…</Panel>}
    {branches.data && !branches.isError && <StaffPager name="branch" page={branches.data} disabled={busy} onChange={(page) => { assignment.reset(); setBranchPage(page) }} />}
    {staff.isPending ? <Panel>Loading staff…</Panel> : staff.isError ? <ErrorState title="Staff list unavailable" onRetry={() => void staff.refetch()} /> : <>
      <div className="ops-card-list">
        {staff.data.items.map((member) => <Panel key={member.userId}>
          <div className="staff-heading">
            <div><h2>{member.fullName}</h2><p>{member.email}</p><small>Member since {formatDateTime(member.createdAt)}</small><p>{member.accessVerified ? 'Verified access' : 'Staff access restricted'}</p></div>
            <button className="danger-button" disabled={busy} onClick={() => { remove.reset(); setRemoving(member) }}>Remove membership</button>
          </div>
          {branches.data && !branches.isError && <fieldset className="assignment-grid">
            <legend>Branch assignments</legend>
            {branches.data.items.map((branch) => {
              const assigned = member.branches.some((item) => item.branchId === branch.id)
              return <label key={branch.id}>
                <input type="checkbox" checked={assigned} onChange={() => assignment.mutate({ member, branch, assigned })}
                  disabled={busy || branches.isFetching || staff.isFetching || (!member.accessVerified && !assigned)} />
                <span>{branch.profile.name}</span><Status value={assigned ? 'ASSIGNED' : 'NOT ASSIGNED'} />
              </label>
            })}
          </fieldset>}
          {assignment.variables?.member.userId === member.userId && <MutationMessage error={assignment.error} />}
        </Panel>)}
      </div>
      <StaffPager name="staff" page={staff.data} disabled={busy} onChange={(page) => { assignment.reset(); setStaffPage(page) }} />
    </>}
    {removing && <ConfirmDialog title={'Remove ' + removing.fullName + '?'} description={'This removes access to ' + selected.restaurantName + ' and its branch assignments. It does not remove access to any other restaurant.'}
      confirmLabel="Remove membership" pending={remove.isPending} error={remove.isError ? safeErrorMessage(remove.error, 'Could not remove this staff membership.') : undefined}
      onCancel={() => setRemoving(null)} onConfirm={() => remove.mutate(removing)} />}
  </>
}
