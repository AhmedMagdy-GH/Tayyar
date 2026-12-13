import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { ErrorState } from '../../components/States'
import { formatMoney } from '../../utils/money'
import { useRestaurantContext } from '../RestaurantContext'
import { MutationMessage, Status } from '../shared'
import type { ManagedItem } from './contracts'
import { menuApi } from './api'
import { MenuPager } from './MenuPager'
import { menuKeys, refreshMenu } from './queryKeys'

export function CategoryItems({ categoryId, onEdit }: { categoryId: string; onEdit: (item: ManagedItem) => void }) {
  const { selected: { restaurantId } } = useRestaurantContext()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const items = useQuery({
    queryKey: menuKeys.itemPage(restaurantId, categoryId, page),
    queryFn: () => menuApi.items(restaurantId, categoryId, page),
  })
  const move = useMutation({
    mutationFn: ({ id, direction, version }: { id: string; direction: 'UP' | 'DOWN'; version: number }) =>
      menuApi.moveItem(restaurantId, categoryId, id, direction, version),
    onSuccess: () => refreshMenu(client, restaurantId),
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return items.refetch()
    },
  })
  if (items.isPending) return <p role="status">Loading items…</p>
  if (items.isError) return <ErrorState title="Menu items could not be loaded" onRetry={() => void items.refetch()} />
  const data = items.data

  return (
    <div className="menu-items">
      <MutationMessage error={move.error} />
      {data.items.length === 0 && <p>This category has no items.</p>}
      {data.items.map((item, index) => (
        <article key={item.id}>
          <div><h3>{item.name}</h3><p>{item.description}</p></div>
          <div className="menu-item-meta">
            <strong>{formatMoney(item.basePrice)}</strong>
            <Status value={item.available ? 'AVAILABLE' : 'UNAVAILABLE'} />
            <div className="ops-row-actions">
              <button onClick={() => onEdit(item)}>Edit item</button>
              <button aria-label={`Move ${item.name} up`} disabled={move.isPending || data.page * data.size + index === 0}
                onClick={() => move.mutate({ id: item.id, direction: 'UP', version: data.version })}>↑</button>
              <button aria-label={`Move ${item.name} down`} disabled={move.isPending || data.page * data.size + index + 1 === data.total}
                onClick={() => move.mutate({ id: item.id, direction: 'DOWN', version: data.version })}>↓</button>
            </div>
          </div>
        </article>
      ))}
      <MenuPager data={data} onPage={setPage} />
    </div>
  )
}
