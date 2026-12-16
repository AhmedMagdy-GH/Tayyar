import { useInfiniteQuery } from '@tanstack/react-query'
import { discoveryApi } from '../api/discovery'
import { queryKeys } from '../api/queryKeys'
import type { Zone } from '../api/contracts'
import { nextPage } from '../utils/pagination'

export function useDeliveryZones(enabled: boolean) {
  const query = useInfiniteQuery({
    queryKey: queryKeys.zones,
    queryFn: ({ pageParam }) => discoveryApi.zones(pageParam),
    initialPageParam: 0,
    getNextPageParam: nextPage,
    enabled,
  })
  const byId = new Map<string, Zone>()
  for (const page of query.data?.pages ?? []) {
    for (const zone of page.items) byId.set(zone.id, zone)
  }
  return {
    byId,
    paging: {
      hasMore: query.hasNextPage,
      loading: query.isFetching,
      failed: query.isError,
      load: () => void (query.hasNextPage ? query.fetchNextPage() : query.refetch()),
    },
  }
}

export type ZonePaging = ReturnType<typeof useDeliveryZones>['paging']
