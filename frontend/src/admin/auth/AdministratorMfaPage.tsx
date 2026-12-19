import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { authApi } from '../../api/auth'
import { safeErrorMessage } from '../../api/errors'
import { queryKeys } from '../../api/queryKeys'
import { useCurrentUser } from '../../hooks/useCustomer'
import { administratorMfaApi, type AdministratorMfaStatus } from './administratorMfaApi'

const statusKey = ['administrator-mfa', 'status'] as const
const keysKey = ['administrator-mfa', 'keys'] as const
const recoveryKey = ['administrator-mfa', 'recovery'] as const

function ErrorMessage({ error }: { error: unknown }) {
  return error ? <p className="form-error" role="alert">{safeErrorMessage(error, 'The passkey action did not complete. Try again.')}</p> : null
}

function Enrollment({ status }: { status: AdministratorMfaStatus }) {
  const location = useLocation()
  const navigate = useNavigate()
  const client = useQueryClient()
  const [authorization, setAuthorization] = useState(() => new URLSearchParams(location.hash.slice(1)).get('grant') ?? '')
  const [code, setCode] = useState('')
  const [label, setLabel] = useState('')
  const [showEnrollment, setShowEnrollment] = useState(Boolean(authorization) || !status.enrolled)
  const refresh = () => client.invalidateQueries({ queryKey: statusKey })
  const sendCode = useMutation({
    mutationFn: administratorMfaApi.sendCode,
    onSuccess: async () => {
      if (location.hash) navigate({ pathname: location.pathname }, { replace: true, state: location.state })
      await refresh()
    },
  })
  const verifyCode = useMutation({ mutationFn: administratorMfaApi.verifyCode, onSuccess: refresh })
  const register = useMutation({
    mutationFn: administratorMfaApi.register,
    onSuccess: async () => { setLabel(''); await refresh() },
  })
  return <>
    {status.enrolled && !showEnrollment && !status.enrollmentReady && !status.emailVerificationPending && (
      <button type="button" onClick={() => setShowEnrollment(true)}>Use an enrollment or recovery authorization</button>
    )}
    {(showEnrollment || status.emailVerificationPending) && !status.enrollmentReady && (
      <form onSubmit={(event) => {
        event.preventDefault()
        sendCode.mutate(authorization)
      }}>
        <label className="form-field">Enrollment authorization<input type="password" autoComplete="off" value={authorization} onChange={(event) => setAuthorization(event.target.value.trim())} required /></label>
        <button type="submit" disabled={sendCode.isPending}>Send verification code</button>
        <ErrorMessage error={sendCode.error} />
      </form>
    )}
    {status.emailVerificationPending && (
      <form onSubmit={(event) => {
        event.preventDefault()
        verifyCode.mutate(code)
        setCode('')
        setAuthorization('')
      }}>
        <label className="form-field">Email verification code<input type="password" autoComplete="off" value={code} onChange={(event) => setCode(event.target.value.trim())} required /></label>
        <button type="submit" disabled={verifyCode.isPending}>Verify email</button>
        <ErrorMessage error={verifyCode.error} />
      </form>
    )}
    {status.enrollmentReady && (
      <form onSubmit={(event) => { event.preventDefault(); register.mutate(label) }}>
        <p>Register two passkeys or security keys. {status.enrollmentKeyCount} registered for this enrollment.</p>
        <label className="form-field">Authenticator label<input value={label} onChange={(event) => setLabel(event.target.value)} required maxLength={80} /></label>
        <button type="submit" disabled={register.isPending}>Register authenticator</button>
        <ErrorMessage error={register.error} />
      </form>
    )}
  </>
}

function RecoveryRequest() {
  const [recoveryCode, setRecoveryCode] = useState('')
  const request = useMutation({ mutationFn: administratorMfaApi.recover })
  return <details>
    <summary>Request assisted recovery</summary>
    <form onSubmit={(event) => {
      event.preventDefault()
      request.mutate(recoveryCode)
      setRecoveryCode('')
    }}>
      <label className="form-field">Recovery code (optional)<input type="password" autoComplete="off" value={recoveryCode} onChange={(event) => setRecoveryCode(event.target.value.trim())} /></label>
      <button type="submit" disabled={request.isPending}>Request recovery</button>
      {request.data && <p role="status">Recovery requested. Reference {request.data.id}.</p>}
      <ErrorMessage error={request.error} />
    </form>
  </details>
}

function PasskeyManagement({ status }: { status: AdministratorMfaStatus }) {
  const client = useQueryClient()
  const [password, setPassword] = useState('')
  const [label, setLabel] = useState('')
  const [reason, setReason] = useState('')
  const [requestId, setRequestId] = useState('')
  const refresh = () => Promise.all([
    client.invalidateQueries({ queryKey: statusKey }), client.invalidateQueries({ queryKey: keysKey }),
    client.invalidateQueries({ queryKey: recoveryKey }),
  ])
  const confirm = useMutation({ mutationFn: administratorMfaApi.refreshProof, onSuccess: refresh })
  const add = useMutation({ mutationFn: administratorMfaApi.register, onSuccess: async () => { setLabel(''); await refresh() } })
  const remove = useMutation({ mutationFn: administratorMfaApi.revokeKey, onSuccess: refresh })
  const approve = useMutation({
    mutationFn: () => administratorMfaApi.approve(requestId, reason),
    onSuccess: async () => { setReason(''); setRequestId(''); await refresh() },
  })
  const keys = useQuery({ queryKey: keysKey, queryFn: administratorMfaApi.keys, enabled: status.fresh })
  const recovery = useQuery({ queryKey: recoveryKey, queryFn: administratorMfaApi.pendingRecoveries, enabled: status.fresh && status.recoveryApprover })

  if (!status.fresh) return (
    <form onSubmit={(event) => {
      event.preventDefault()
      confirm.mutate(password)
      setPassword('')
    }}>
      <label className="form-field">Password<input type="password" autoComplete="current-password" value={password}
        onChange={(event) => setPassword(event.target.value)} required /></label>
      <button className="primary-button" type="submit" disabled={confirm.isPending}>Confirm password and passkey</button>
      <ErrorMessage error={confirm.error} />
    </form>
  )
  return <>
    {keys.data?.map((key) => <div key={key.credentialId}>
      <span>{key.label}</span>
      <button type="button" disabled={remove.isPending || status.keyCount <= 2}
        onClick={() => remove.mutate(key.credentialId)}>Revoke {key.label}</button>
    </div>)}
    <ErrorMessage error={keys.error ?? remove.error} />
    <form onSubmit={(event) => { event.preventDefault(); add.mutate(label) }}>
      <label className="form-field">Authenticator label<input value={label} onChange={(event) => setLabel(event.target.value)} required maxLength={80} /></label>
      <button type="submit" disabled={add.isPending}>Register another authenticator</button>
      <ErrorMessage error={add.error} />
    </form>
    {status.recoveryApprover && <form onSubmit={(event) => { event.preventDefault(); approve.mutate() }}>
      <h2>Recovery approvals</h2>
      <label className="form-field">Recovery request
        <select value={requestId} onChange={(event) => setRequestId(event.target.value)} required>
          <option value="">Choose request</option>
          {recovery.data?.map((entry) => <option key={entry.id} value={entry.id}>{entry.accountId} · {entry.id}</option>)}
        </select>
      </label>
      <label className="form-field">Identity verification reason<textarea value={reason} required
        onChange={(event) => setReason(event.target.value)} maxLength={1000} /></label>
      <button type="submit" disabled={approve.isPending}>Approve recovery request</button>
      <ErrorMessage error={recovery.error ?? approve.error} />
    </form>}
  </>
}

function PendingAdministrator({ status }: { status: AdministratorMfaStatus }) {
  const client = useQueryClient()
  const location = useLocation()
  const navigate = useNavigate()
  const [codes, setCodes] = useState<string[]>([])
  async function continueToAdmin() {
    await client.fetchQuery({ queryKey: queryKeys.currentUser, queryFn: authApi.currentUser, staleTime: 0 })
    const requested = (location.state as { returnTo?: string } | null)?.returnTo
    const destination = requested?.startsWith('/admin/') && !requested.includes(String.fromCharCode(92)) ? requested : '/admin'
    navigate(destination, { replace: true })
  }
  const finish = useMutation({
    mutationFn: administratorMfaApi.signIn,
    onSuccess: async ({ recoveryCodes }) => {
      if (recoveryCodes.length) setCodes(recoveryCodes)
      else await continueToAdmin()
    },
  })
  if (codes.length) return <>
    <h2>Save your recovery codes</h2>
    <p>Store these codes securely. They start assisted recovery if you lose your keys.</p>
    <ul>{codes.map((code) => <li key={code}><code>{code}</code></li>)}</ul>
    <button className="primary-button" type="button" onClick={() => void continueToAdmin()}>I saved my codes</button>
  </>
  const ready = status.enrollmentReady ? status.enrollmentKeyCount >= 2 : status.enrolled && !status.emailVerificationPending
  return <>
    <Enrollment status={status} />
    {ready && <button className="primary-button" type="button" disabled={finish.isPending}
      onClick={() => finish.mutate()}>Verify administrator passkey</button>}
    <ErrorMessage error={finish.error} />
    {status.enrolled && <RecoveryRequest />}
  </>
}

export function AdministratorMfaPage() {
  const session = useCurrentUser()
  const location = useLocation()
  const eligible = Boolean(session.data?.administratorMfaManaged)
  const status = useQuery({ queryKey: statusKey, queryFn: administratorMfaApi.status, enabled: eligible, retry: false })
  if (session.isError) return <ErrorMessage error={session.error} />
  if (session.isPending) return <p className="session-loading" role="status">Checking your session…</p>
  if (!session.data) return <Navigate to="/login" replace state={{ from: location.pathname + location.hash }} />
  if (!eligible) return <Navigate to="/" replace />
  return <main className="shell customer-page">
    <section className="ops-panel">
      <h1>Administrator passkeys</h1>
      <ErrorMessage error={status.error} />
      {status.isPending && <p role="status">Loading passkey status…</p>}
      {status.data?.staged && <PendingAdministrator status={status.data} />}
      {status.data && !status.data.staged && <><PasskeyManagement status={status.data} /><Link to="/admin">Back to Admin</Link></>}
    </section>
  </main>
}
