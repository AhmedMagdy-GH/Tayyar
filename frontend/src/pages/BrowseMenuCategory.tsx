import type { ReactNode } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import type { MenuCategory, MenuItem } from '../api/contracts'
import { discoveryApi, MenuVersionChanged } from '../api/discovery'
import { nextPage } from '../utils/pagination'

type Props = {
  restaurantId: string
  branchId: string
  category: MenuCategory
  menuVersion: number
  index: number
  demo: boolean
  reloadMenu: () => void
  renderItem: (item: MenuItem, index: number) => ReactNode
}

export function BrowseMenuCategory({ restaurantId, branchId, category, menuVersion, index, demo, reloadMenu, renderItem }: Props) {
  const first = category.items
  const itemPages = useInfiniteQuery({
    queryKey: ['restaurant-menu-items', restaurantId, branchId, category.id, menuVersion, first.size, first.total],
    initialPageParam: first.page,
    initialData: { pages: [first], pageParams: [first.page] },
    enabled: false,
    retry: false,
    queryFn: async ({ pageParam }) => {
      const menu = await discoveryApi.menu(restaurantId, branchId, {
        categoryId: category.id, itemPage: pageParam, expectedVersion: menuVersion,
      })
      return menu.categories.items[0]?.items ?? { page: pageParam, size: first.size, items: [], total: 0 }
    },
    getNextPageParam: nextPage,
  })
  const outdated = itemPages.error instanceof MenuVersionChanged
  const items = new Map(first.items.map((item) => [item.id, item]))
  if (!outdated) {
    for (const page of itemPages.data.pages.slice(1)) {
      for (const item of page.items) {
        if (!items.has(item.id)) items.set(item.id, item)
      }
    }
  }

  return (
    <section className="menu-section" id={`category-${category.id}`}>
      <div className="menu-section__heading">
        <span>{String(index + 1).padStart(2, '0')}</span>
        <div><h2>{category.name}</h2>{category.description && <p>{category.description}</p>}</div>
      </div>
      <div className="menu-grid">{Array.from(items.values(), renderItem)}</div>
      {!demo && !outdated && itemPages.hasNextPage && (
        <button className="secondary-button" disabled={itemPages.isFetching}
          aria-label={`Load more items in ${category.name}`} onClick={() => void itemPages.fetchNextPage()}>
          {itemPages.isFetchingNextPage ? 'Loading items…' : 'Load more items'}
        </button>
      )}
      {outdated ? (
        <div role="alert">
          <p>The restaurant updated this menu.</p>
          <button className="secondary-button" onClick={reloadMenu}>Reload menu</button>
        </div>
      ) : itemPages.isFetchNextPageError && <p role="alert">More items could not be loaded. Try again.</p>}
    </section>
  )
}
