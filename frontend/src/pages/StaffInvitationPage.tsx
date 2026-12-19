import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { safeErrorMessage } from '../api/errors'
import { endSession } from '../api/sessionCache'
import { BrandLogo } from '../components/BrandLogo'
import { useCurrentUser } from '../hooks/useCustomer'
import { staffInvitationsApi } from '../restaurant/staffInvitationsApi'

export function StaffInvitationPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const client = useQueryClient()
  const session = useCurrentUser()
  const token = new URLSearchParams(location.hash.slice(1)).get('token') ?? ''
  const valid = /^[A-Za-z0-9_-]{43}$/.test(token)
  const accept = useMutation({
    mutationFn: () => staffInvitationsApi.accept(token),
    onSuccess: () => {
      endSession(client)
      navigate('/login', { replace: true, state: { from: '/restaurant', staffInvitationAccepted: true } })
    },
  })

  return (
    <main className="shell customer-page">
      <BrandLogo />
      <section className="state-card">
        <h1>Staff invitation</h1>
        {!valid ? <p>Open the invitation link sent to your email address.</p>
          : session.isPending ? <p role="status">Checking your session…</p>
            : session.isError ? <button type="button" onClick={() => void session.refetch()}>Retry session</button>
              : session.data ? (
                <>
                  <p>Accept using the account for your invited email address.</p>
                  {accept.isError && <p role="alert">{safeErrorMessage(accept.error, 'The invitation could not be accepted.')}</p>}
                  <button className="primary-button" type="button" disabled={accept.isPending}
                    onClick={() => accept.mutate()}>{accept.isPending ? 'Accepting…' : 'Accept staff invitation'}</button>
                </>
              ) : (
                <>
                  <p>Sign in or create an account using the email address where you received the invitation.</p>
                  <Link replace className="primary-button" to="/login" state={{ from: location.pathname + location.hash }}>Sign in</Link>
                  <Link replace to="/register" state={{ from: location.pathname + location.hash }}>Create an account</Link>
                </>
              )}
      </section>
    </main>
  )
}
