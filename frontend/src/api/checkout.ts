import { mutate } from './client'
import type { CheckoutInput, CheckoutQuote, CheckoutSummary } from './contracts'

export const checkoutApi = {
  quote(input: Omit<CheckoutInput, 'quoteVersion'>) {
    return mutate<CheckoutQuote>('/checkout/quote', { method: 'POST', body: JSON.stringify(input) })
  },
  place(input: CheckoutInput, idempotencyKey: string) {
    return mutate<CheckoutSummary>('/checkout', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify(input),
    })
  },
}
