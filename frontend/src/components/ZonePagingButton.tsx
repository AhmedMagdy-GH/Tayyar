import type { ZonePaging } from '../hooks/useDeliveryZones'

export function ZonePagingButton({ paging }: { paging?: ZonePaging }) {
  if (!paging || (!paging.hasMore && !paging.failed)) return null
  const label = paging.loading ? 'Loading areas…' : paging.failed ? 'Retry areas' : 'Load more areas'
  return <button className="zone-paging-button" type="button" onClick={paging.load} disabled={paging.loading}>{label}</button>
}
