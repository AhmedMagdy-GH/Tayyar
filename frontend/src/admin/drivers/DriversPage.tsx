import { PageHeader } from '../shared'
import { DriverAssignmentForm } from './DriverAssignmentForm'
import { DriverDirectory } from './DriverDirectory'
import { DriverProvisionForm } from './DriverProvisionForm'

export function AdminDriversPage() {
  return (
    <>
      <PageHeader title="Driver oversight" description="Provision drivers and assign deliveries." />
      <div className="admin-two-column">
        <DriverProvisionForm />
        <DriverAssignmentForm />
      </div>
      <DriverDirectory />
    </>
  )
}
