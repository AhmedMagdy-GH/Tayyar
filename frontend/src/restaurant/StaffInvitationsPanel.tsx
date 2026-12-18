import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ErrorState } from '../components/States'
import { useRestaurantContext } from './RestaurantContext'
import { formatDateTime, MutationMessage, Panel, Status } from './shared'
import { staffInvitationsApi, staffInvitationsKey, type StaffInvitation } from './staffInvitationsApi'

const schema = z.object({
  email: z.string().trim().toLowerCase().pipe(z.email('Enter a valid email address')),
  branchIds: z.array(z.string()).max(20, 'Choose up to 20 branches'),
})
type InvitationForm = z.infer<typeof schema>

function deliveryNotice(invitation: StaffInvitation) {
  switch (invitation.deliveryState) {
    case 'SENT': return 'Email submitted to the delivery provider.'
    case 'FAILED': return 'Email could not be submitted. Resend to issue a new link.'
    case 'SIMULATED': return 'Email delivery was simulated.'
    case 'PENDING': return 'Email delivery is pending.'
  }
}

export function StaffInvitationsPanel() {
  const { selected } = useRestaurantContext()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [notice, setNotice] = useState<string>()
  const key = staffInvitationsKey(selected.restaurantId)
  const list = useQuery({
    queryKey: [...key, page],
    queryFn: () => staffInvitationsApi.list(selected.restaurantId, page),
  })
  const form = useForm<InvitationForm>({ resolver: zodResolver(schema), defaultValues: { email: '', branchIds: [] } })
  const refresh = () => client.invalidateQueries({ queryKey: key })
  const create = useMutation({
    mutationFn: ({ email, branchIds }: InvitationForm) => staffInvitationsApi.create(selected.restaurantId, email, branchIds),
    onSuccess: async (invitation) => {
      setNotice(deliveryNotice(invitation))
      form.reset()
      setPage(0)
      await refresh()
    },
  })
  const change = useMutation({
    mutationFn: ({ invitation, action }: { invitation: StaffInvitation; action: 'resend' | 'revoke' }) =>
      staffInvitationsApi.change(selected.restaurantId, invitation.id, action),
    onSuccess: async (invitation, { action }) => {
      setNotice(action === 'resend' ? deliveryNotice(invitation) : 'Invitation closed.')
      await refresh()
    },
  })
  const pending = create.isPending || change.isPending

  return (
    <Panel title="Staff invitations">
      <form className="ops-form inline-form" onSubmit={form.handleSubmit((value) => {
        change.reset()
        setNotice(undefined)
        create.mutate(value)
      })} noValidate>
        <label>Email<input type="email" autoComplete="email" {...form.register('email')}
          aria-invalid={Boolean(form.formState.errors.email)}
          aria-describedby={form.formState.errors.email ? 'staff-email-error' : undefined} /></label>
        {form.formState.errors.email && <span id="staff-email-error" className="field-error">{form.formState.errors.email.message}</span>}
        {selected.branches.length > 0 && (
          <label>Branch access (optional)
            <select multiple {...form.register('branchIds')} aria-invalid={Boolean(form.formState.errors.branchIds)}>
              {selected.branches.map(({ branchId, branchName }) => <option key={branchId} value={branchId}>{branchName}</option>)}
            </select>
          </label>
        )}
        {form.formState.errors.branchIds && <span className="field-error">{form.formState.errors.branchIds.message}</span>}
        <button className="primary-button" disabled={pending}>{create.isPending ? 'Sending…' : 'Send staff invitation'}</button>
      </form>
      <MutationMessage error={create.error ?? change.error} success={notice} />
      {list.isPending && <p role="status">Loading staff invitations…</p>}
      {list.isError && <ErrorState title="Staff invitations unavailable" onRetry={() => void list.refetch()} />}
      {list.data && (
        <>
          {list.data.items.map((invitation) => (
            <article className="staff-heading" key={invitation.id}>
              <div>
                <strong>{invitation.email}</strong> <Status value={invitation.state} />
                {invitation.state === 'PENDING' && (
                  <p>{deliveryNotice(invitation)} Expires {formatDateTime(invitation.expiresAt)}.</p>
                )}
              </div>
              <div className="ops-row-actions">
                {(invitation.state === 'PENDING' || invitation.state === 'EXPIRED') && (
                  <button type="button" disabled={pending} onClick={() => {
                    create.reset()
                    setNotice(undefined)
                    change.mutate({ invitation, action: 'resend' })
                  }}>Resend</button>
                )}
                {invitation.state === 'PENDING' && (
                  <button type="button" disabled={pending} onClick={() => {
                    create.reset()
                    setNotice(undefined)
                    change.mutate({ invitation, action: 'revoke' })
                  }}>Revoke</button>
                )}
              </div>
            </article>
          ))}
          {list.data.total > list.data.size && (
            <nav className="ops-row-actions" aria-label="Staff invitation pages">
              <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
              <button type="button" disabled={(page + 1) * list.data.size >= list.data.total} onClick={() => setPage(page + 1)}>Next</button>
            </nav>
          )}
        </>
      )}
    </Panel>
  )
}
