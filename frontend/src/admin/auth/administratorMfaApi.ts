import { clearCsrfToken, mutate, request } from '../../api/client'

export type AdministratorMfaStatus = {
  staged: boolean
  enrolled: boolean
  keyCount: number
  fresh: boolean
  recoveryApprover: boolean
  emailVerificationPending: boolean
  enrollmentReady: boolean
  enrollmentKeyCount: number
}
type CreationOptions = Parameters<typeof PublicKeyCredential.parseCreationOptionsFromJSON>[0]
type RequestOptions = Parameters<typeof PublicKeyCredential.parseRequestOptionsFromJSON>[0]
type Challenge<T> = { challengeId: string; options: T }
type Key = { credentialId: string; label: string; created: string; lastUsed: string }
type PendingRecovery = {
  id: string; accountId: string; expiresAt: string; recoveryCodePresented: boolean;
  ownerApproved: boolean; securityApproved: boolean;
}

const base = '/admin-mfa'
const post = <T>(suffix: string, body?: unknown) => mutate<T>(base + suffix, {
  method: 'POST', body: body === undefined ? undefined : JSON.stringify(body),
})

async function assertion(challenge: Challenge<RequestOptions>) {
  const publicKey = PublicKeyCredential.parseRequestOptionsFromJSON(challenge.options)
  const result = await navigator.credentials.get({ publicKey })
  if (!(result instanceof PublicKeyCredential)) throw new Error('Passkey verification was not completed.')
  return { challengeId: challenge.challengeId, credential: result.toJSON() }
}

export const administratorMfaApi = {
  status: () => request<AdministratorMfaStatus>(base + '/status'),
  sendCode: (authorization: string) => post<void>('/enrollment/email', { authorization }),
  verifyCode: (code: string) => post<void>('/enrollment/email/verification', { code }),
  async register(label: string) {
    const challenge = await post<Challenge<CreationOptions>>('/keys/registration-options')
    const publicKey = PublicKeyCredential.parseCreationOptionsFromJSON(challenge.options)
    const result = await navigator.credentials.create({ publicKey })
    if (!(result instanceof PublicKeyCredential)) throw new Error('Passkey registration was not completed.')
    return post<Key>('/keys', { label, challengeId: challenge.challengeId, credential: result.toJSON() })
  },
  async signIn() {
    const challenge = await post<Challenge<RequestOptions>>('/session/options')
    const result = await post<{ recoveryCodes: string[] }>('/session', await assertion(challenge))
    clearCsrfToken()
    return result
  },
  async refreshProof(password: string) {
    const challenge = await post<Challenge<RequestOptions>>('/fresh/options', { password })
    await post<void>('/fresh', await assertion(challenge))
    clearCsrfToken()
  },
  keys: () => request<Key[]>(base + '/keys'),
  async revokeKey(id: string) {
    await mutate<void>(base + '/keys/' + encodeURIComponent(id), { method: 'DELETE' })
    clearCsrfToken()
  },
  recover: (recoveryCode: string) => post<{ id: string }>('/recovery', { recoveryCode: recoveryCode || null }),
  pendingRecoveries: () => request<PendingRecovery[]>(base + '/recovery'),
  approve: (id: string, identityVerificationReason: string) =>
    post<void>('/recovery/' + encodeURIComponent(id) + '/approval', { identityVerificationReason }),
}
