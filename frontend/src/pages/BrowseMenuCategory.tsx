import type { ReactNode } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import type { MenuCategory, MenuItem } from '../api/contracts'
import { discoveryApi } from '../api/discovery'
import { nextPage } from '../utils/pagination'

type Props = {
  restaurantId: string
  branchId: string
  category: MenuCategory
  index: number
  demo: boolean
  renderItem: (item: MenuItem, index: number) => ReactNode
}

export function BrowseMenuCategory({ restaurantId, branchId, category, index, demo, renderItem }: Props) {
  const first = category.items
  const itemPages = useInfiniteQuery({
    queryKey: ['restaurant-menu-items', restaurantId, branchId, category.id],
    initialPageParam: first.page,
    initialData: { pages: [first], pageParams: [first.page] },
    enabled: false,
    queryFn: async ({ pageParam }) => {
      const menu = await discoveryApi.menu(restaurantId, branchId, { categoryId: category.id, itemPage: pageParam })
      return menu.categories.items[0]?.items ?? { page: pageParam, size: first.size, items: [], total: 0 }
    },
    getNextPageParam: nextPage,
  })
  const items = new Map(first.items.map((item) => [item.id, item]))
  for (const page of itemPages.data.pages.slice(1)) {
    for (const item of page.items) {
      if (!items.has(item.id)) items.set(item.id, item)
    }
  }

  return (
    <section className="menu-section" id={`category-${category.id}`}>
      <div className="menu-section__heading">
        <span>{String(index + 1).padStart(2, '0')}</span>
        <div><h2>{category.name}</h2>{category.description && <p>{category.description}</p>}</div>
      </div>
      <div className="menu-grid">{Array.from(items.values(), renderItem)}</div>
      {!demo && itemPages.hasNextPage && (
        <button className="secondary-button" disabled={itemPages.isFetching}
          aria-label={`Load more items in ${category.name}`} onClick={() => void itemPages.fetchNextPage()}>
          {itemPages.isFetchingNextPage ? 'Loading items…' : 'Load more items'}
        </button>
      )}
      {itemPages.isFetchNextPageError && <p role="alert">More items could not be loaded. Try again.</p>}
    </section>
  )
}
