import { z } from 'zod'
import type { CheckoutInput } from '../api/contracts'

const attemptSchema = z.object({
  key: z.string().regex(/^[A-Za-z0-9_-]{16,128}$/),
  input: z.object({
    cartId: z.string().min(1).max(128),
    cartVersion: z.number().int().nonnegative(),
    savedAddressId: z.string().min(1).max(128),
    paymentMethod: z.literal('CASH'),
    promotionCode: z.string().max(64).optional(),
    quoteVersion: z.string().regex(/^[0-9a-f]{64}$/).optional(),
  }),
})

export type CheckoutAttempt = { key: string; input: CheckoutInput }
const storageKey = (customer: string) => `tayyar.checkout.attempt.${customer}`

export function readCheckoutAttempt(customer: string): CheckoutAttempt | null {
  try {
    const saved = sessionStorage.getItem(storageKey(customer))
    if (!saved) return null
    const parsed = attemptSchema.safeParse(JSON.parse(saved))
    return parsed.success ? parsed.data : null
  } catch {
    return null
  }
}

export function writeCheckoutAttempt(customer: string, attempt: CheckoutAttempt | null) {
  try {
    if (attempt) sessionStorage.setItem(storageKey(customer), JSON.stringify(attempt))
    else sessionStorage.removeItem(storageKey(customer))
  } catch {
    // In-page recovery is still available when the browser blocks session storage.
  }
}
