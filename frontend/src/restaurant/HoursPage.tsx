import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import type { BranchSchedule, WeeklyHours } from '../api/contracts'
import { queryKeys } from '../api/queryKeys'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { ErrorState } from '../components/States'
import { useRestaurantContext } from './RestaurantContext'
import { MutationMessage, PageHeader, Panel } from './shared'

const days = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

export function HoursPage() {
  const { selected: { restaurantId } } = useRestaurantContext()
  const [branchId, setBranchId] = useState('')
  const branches = useQuery({
    queryKey: queryKeys.branches(restaurantId),
    queryFn: () => restaurantOperationsApi.branches(restaurantId),
  })
  const options = branches.data?.items ?? []
  const active = options.find((branch) => branch.id === branchId) ?? options[0]

  return (
    <>
      <PageHeader title="Opening hours" description="Set one opening interval per weekday." />
      {branches.isPending && <Panel>Loading branches…</Panel>}
      {branches.isError && <ErrorState title="Branches could not be loaded" onRetry={() => void branches.refetch()} />}
      {branches.isSuccess && !active && <Panel>Add a branch before setting opening hours.</Panel>}
      {active && (
        <>
          <Panel>
            <label className="compact-select">Branch
              <select value={active.id} onChange={(event) => setBranchId(event.target.value)}>
                {options.map((branch) => <option key={branch.id} value={branch.id}>{branch.profile.name}</option>)}
              </select>
            </label>
          </Panel>
          <ScheduleEditor key={active.id} restaurantId={restaurantId} branchId={active.id} />
        </>
      )}
    </>
  )
}

function ScheduleEditor({ restaurantId, branchId }: { restaurantId: string; branchId: string }) {
  const client = useQueryClient()
  const key = queryKeys.branchHours(restaurantId, branchId)
  const schedule = useQuery({ queryKey: key, queryFn: () => restaurantOperationsApi.hours(restaurantId, branchId) })
  const [draft, setDraft] = useState<BranchSchedule | null>(null)
  const save = useMutation({
    mutationFn: (input: BranchSchedule) => restaurantOperationsApi.updateHours(restaurantId, branchId, input),
    onSuccess: (saved) => {
      client.setQueryData(key, saved)
      setDraft(null)
      void client.invalidateQueries({ queryKey: queryKeys.restaurantContext })
    },
  })
  const current = draft ?? schedule.data
  const conflict = (draft && draft.version !== schedule.data?.version)
    || (save.error instanceof ApiError && save.error.status === 409)

  function changeDay(weekday: number, next: WeeklyHours | null) {
    if (!current) return
    save.reset()
    const weekly = current.weekly.filter((row) => row.weekday !== weekday)
    if (next) weekly.push(next)
    setDraft({ ...current, weekly: weekly.sort((left, right) => left.weekday - right.weekday) })
  }

  async function loadCurrentHours() {
    const refreshed = await schedule.refetch()
    if (refreshed.isSuccess) {
      setDraft(null)
      save.reset()
    }
  }

  return (
    <Panel title="Weekly schedule">
      {schedule.isPending && <p role="status">Loading schedule…</p>}
      {schedule.isError && <ErrorState title="Schedule could not be loaded" onRetry={() => void schedule.refetch()} />}
      {current && (
        <form className="hours-editor" onSubmit={(event) => {
          event.preventDefault()
          if (draft && !conflict && schedule.isSuccess && !schedule.isFetching && !save.isPending) save.mutate(draft)
        }}>
          {days.map((day, index) => {
            const weekday = index + 1
            const row = current.weekly.find((item) => item.weekday === weekday)
            const disabled = Boolean(conflict) || save.isPending
            return (
              <div className="hours-row" key={day}>
                <label><input type="checkbox" checked={Boolean(row)} disabled={disabled} onChange={(event) => {
                  changeDay(weekday, event.target.checked ? { weekday, opensAt: '09:00', closesAt: '22:00' } : null)
                }} /> {day}</label>
                {row ? (
                  <>
                    <label>Opens <input type="time" required value={row.opensAt.slice(0, 5)} disabled={disabled}
                      onChange={(event) => changeDay(weekday, { ...row, opensAt: event.target.value })} /></label>
                    <label>Closes <input type="time" required value={row.closesAt.slice(0, 5)} disabled={disabled}
                      onChange={(event) => changeDay(weekday, { ...row, closesAt: event.target.value })} /></label>
                  </>
                ) : <span>Closed</span>}
              </div>
            )
          })}
          {conflict ? (
            <div role="alert">
              <p>The schedule changed while you were editing. Load the current hours before editing again.</p>
              <button type="button" disabled={schedule.isFetching} onClick={() => void loadCurrentHours()}>Load current hours</button>
            </div>
          ) : <MutationMessage error={save.error} success={save.isSuccess ? 'Hours updated.' : undefined} />}
          <button className="primary-button" disabled={!draft || Boolean(conflict) || !schedule.isSuccess || schedule.isFetching || save.isPending}>
            Save schedule
          </button>
        </form>
      )}
    </Panel>
  )
}
