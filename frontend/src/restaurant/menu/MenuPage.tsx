import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { ErrorState } from '../../components/States'
import { useRestaurantContext } from '../RestaurantContext'
import { MutationMessage, PageHeader, Panel, Status } from '../shared'
import { menuApi } from './api'
import { BranchOverrides } from './BranchOverrides'
import { CategoryItems } from './CategoryItems'
import { CategoryEditor, ItemEditor } from './MenuEditors'
import { menuKeys, refreshMenu } from './queryKeys'
import './menu.css'

export function MenuManagementPage() {
  const { selected } = useRestaurantContext()
  return <MenuWorkspace key={selected.restaurantId} />
}

function MenuWorkspace() {
  const { selected: { restaurantId, restaurantName } } = useRestaurantContext()
  const client = useQueryClient()
  const [openCategory, setOpenCategory] = useState<string | null>(null)
  const [editingCategory, setEditingCategory] = useState<string | null>(null)
  const [editingItem, setEditingItem] = useState<string | null>(null)
  const [categoryId, setCategoryId] = useState('')
  const menu = useQuery({
    queryKey: menuKeys.menu(restaurantId),
    queryFn: () => menuApi.menu(restaurantId),
    retry: false,
  })
  const categories = useQuery({
    queryKey: menuKeys.categories(restaurantId),
    queryFn: () => menuApi.categories(restaurantId),
    enabled: menu.isSuccess,
  })
  const create = useMutation({
    mutationFn: () => menuApi.createMenu(restaurantId, `${restaurantName} menu`),
    onSuccess: () => refreshMenu(client, restaurantId),
  })
  const reorder = useMutation({
    mutationFn: ({ ids, version }: { ids: string[]; version: number }) =>
      menuApi.reorderCategories(restaurantId, ids, version),
    onSuccess: () => refreshMenu(client, restaurantId),
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return refreshMenu(client, restaurantId)
    },
  })

  if (menu.isPending) return <><PageHeader title="Menu" /><Panel>Loading menu…</Panel></>
  if (menu.isError) {
    if (!(menu.error instanceof ApiError && menu.error.status === 404)) {
      return <ErrorState title="Menu could not be loaded" onRetry={() => void menu.refetch()} />
    }
    return (
      <>
        <PageHeader title="Menu" description="Create a menu before adding categories and items." />
        <Panel>
          <MutationMessage error={create.error} />
          <button className="primary-button" onClick={() => create.mutate()} disabled={create.isPending}>
            {create.isPending ? 'Creating…' : 'Create menu'}
          </button>
        </Panel>
      </>
    )
  }

  const categoryPage = categories.data
  function moveCategory(index: number, offset: number) {
    if (!categoryPage) return
    const ids = categoryPage.items.map((category) => category.id)
    const target = index + offset
    const current = ids[index]
    ids[index] = ids[target]
    ids[target] = current
    reorder.mutate({ ids, version: categoryPage.version })
  }

  return (
    <>
      <PageHeader title={menu.data.name} />
      <div className="ops-split">
        <CategoryEditor
          key={`category-${editingCategory ?? 'new'}`} restaurantId={restaurantId} editingId={editingCategory}
          version={categoryPage?.version} onClose={() => setEditingCategory(null)}
        />
        <ItemEditor
          key={`item-${editingItem ?? 'new'}`} restaurantId={restaurantId} editingId={editingItem}
          categoryId={categoryId} categories={categoryPage?.items ?? []}
          onCategoryChange={setCategoryId} onClose={() => setEditingItem(null)}
        />
      </div>
      {categories.isPending && <p role="status">Loading categories…</p>}
      {categories.isError && <ErrorState title="Categories could not be loaded" onRetry={() => void categories.refetch()} />}
      <MutationMessage error={reorder.error} />
      <div className="ops-card-list">
        {categoryPage?.items.map((category, index, siblings) => {
          const isOpen = openCategory === category.id
          return (
            <Panel key={category.id} title={category.name} actions={
              <div className="ops-row-actions">
                <Status value={category.active ? 'ACTIVE' : 'INACTIVE'} />
                <button onClick={() => setEditingCategory(category.id)}>Edit</button>
                <button disabled={index === 0 || reorder.isPending} onClick={() => moveCategory(index, -1)}>Move up</button>
                <button disabled={index === siblings.length - 1 || reorder.isPending} onClick={() => moveCategory(index, 1)}>Move down</button>
              </div>
            }>
              <p>{category.description}</p>
              <div className="ops-row-actions">
                <button type="button" aria-expanded={isOpen} onClick={() => setOpenCategory(isOpen ? null : category.id)}>
                  {isOpen ? 'Hide items' : 'Show items'} <span className="sr-only">for {category.name}</span>
                </button>
              </div>
              {isOpen && <CategoryItems categoryId={category.id} onEdit={(item) => {
                setCategoryId(item.categoryId)
                setEditingItem(item.id)
              }} />}
            </Panel>
          )
        })}
      </div>
      <BranchOverrides />
    </>
  )
}
