import { render, screen } from '@testing-library/react'
import { lazy, Suspense } from 'react'
import { readCheckoutAttempt, writeCheckoutAttempt, type CheckoutAttempt } from '../pages/checkoutAttempt'
import { AppErrorBoundary } from './AppErrorBoundary'

it('contains a rejected workspace import and leaves an uncertain checkout attempt recoverable', async () => {
  const attempt: CheckoutAttempt = {
    key: 'checkout-retry-key-1',
    input: { cartId: 'cart-1', cartVersion: 4, savedAddressId: 'address-1', paymentMethod: 'CASH' },
  }
  writeCheckoutAttempt('test-user', attempt)
  const Workspace = lazy(async () => { throw new Error('Private deployment details') })
  try {
    render(
      <>
        <header>Tayyar navigation</header>
        <AppErrorBoundary>
          <AppErrorBoundary workspace="Admin operations">
            <Suspense fallback="Opening workspace">
              <Workspace />
            </Suspense>
          </AppErrorBoundary>
        </AppErrorBoundary>
      </>,
      { onCaughtError: () => undefined },
    )
    expect(await screen.findByRole('heading', { name: 'Admin operations could not open' })).toBeInTheDocument()
    expect(screen.getByText('Tayyar navigation')).toBeInTheDocument()
    expect(screen.queryByText('Private deployment details')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reload page' })).toBeEnabled()
    expect(screen.getByRole('link', { name: 'Go to Tayyar home' })).toHaveAttribute('href', '/')
    expect(readCheckoutAttempt('test-user')).toEqual(attempt)
  } finally {
    writeCheckoutAttempt('test-user', null)
  }
})

it('recovers from a render error above any workspace without requiring router providers', async () => {
  function BrokenProvider(): never { throw new Error('Rendering failed') }
  render(<AppErrorBoundary><BrokenProvider /></AppErrorBoundary>, { onCaughtError: () => undefined })
  expect(await screen.findByRole('heading', { name: 'Tayyar could not open this page' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Go to Tayyar home' })).toHaveAttribute('href', '/')
})

it('offers checkout recovery if a customer page module fails to load', async () => {
  const CustomerPage = lazy(async () => { throw new Error('Chunk unavailable') })
  render(<AppErrorBoundary><Suspense fallback="Loading page"><CustomerPage /></Suspense></AppErrorBoundary>,
    { onCaughtError: () => undefined })
  expect(await screen.findByRole('heading', { name: 'Tayyar could not open this page' })).toBeInTheDocument()
  expect(screen.getByText(/reopen checkout to check an order attempt/i)).toBeInTheDocument()
  expect(screen.queryByText('Chunk unavailable')).not.toBeInTheDocument()
})
