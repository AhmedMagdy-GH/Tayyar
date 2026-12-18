import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { conflictMessage, Empty, formatDateTime, Loading, Message, Pager, shortId, Status } from '../shared'
import { driversApi } from './api'
import { driverKeys } from './queryKeys'

export function DriverDirectory() {
  const [state, setState] = useState('')
  const [accountStatus, setAccountStatus] = useState('')
  const [page, setPage] = useState(0)
  const filters = { state, accountStatus, page }
  const drivers = useQuery({ queryKey: driverKeys.list(filters), queryFn: () => driversApi.list(filters), retry: false })

  return (
    <section aria-label="Driver directory">
      <div className="admin-filters">
        <label>Account status
          <select value={accountStatus} onChange={(event) => { setAccountStatus(event.target.value); setPage(0) }}>
            <option value="">Any status</option><option>ACTIVE</option><option>SUSPENDED</option>
          </select>
        </label>
        <label>Driver state
          <select value={state} onChange={(event) => { setState(event.target.value); setPage(0) }}>
            <option value="">Any state</option><option>OFFLINE</option><option>AVAILABLE</option><option>BUSY</option>
          </select>
        </label>
      </div>
      {drivers.isPending && <Loading />}
      {drivers.isError && <Message>{conflictMessage(drivers.error, 'Drivers could not be loaded.')}</Message>}
      {drivers.isSuccess && (
        <>
          <div className="admin-card-grid">
            {drivers.data.items.map((driver) => (
              <article className="admin-list-card" key={driver.driverId}>
                <div>
                  <Status value={driver.state} /> <Status value={driver.accountStatus} />
                  <h2>Driver {shortId(driver.driverId)}</h2>
                  <p>{driver.activeAssignment ? (
                    <Link to={`/admin/orders/${driver.activeAssignment.orderId}`}>
                      Active order {shortId(driver.activeAssignment.orderId)}
                    </Link>
                  ) : 'No active assignment'}</p>
                  <small>Updated {formatDateTime(driver.updatedAt)} · version {driver.version}</small>
                </div>
              </article>
            ))}
          </div>
          {!drivers.data.items.length && <Empty />}
          <Pager page={drivers.data.page} size={drivers.data.size} total={drivers.data.total} onPage={setPage} />
        </>
      )}
    </section>
  )
}
