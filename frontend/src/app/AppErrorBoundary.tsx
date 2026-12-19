import { Component, type ReactNode } from 'react'

type Props = { children: ReactNode; workspace?: string }
type State = { failed: boolean }

export class AppErrorBoundary extends Component<Props, State> {
  state: State = { failed: false }

  static getDerivedStateFromError(): State {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    const { workspace } = this.props

    return (
      <main className="shell customer-page">
        <section className="state-card" role="alert">
          <h2>{workspace ? `${workspace} could not open` : 'Tayyar could not open this page'}</h2>
          <p>{workspace ? 'Reload to try again.' : 'Reload to try again. You can reopen checkout to check an order attempt.'}</p>
          <button className="primary-button" type="button" onClick={() => window.location.reload()}>Reload page</button>
          <a href="/">Go to Tayyar home</a>
        </section>
      </main>
    )
  }
}
