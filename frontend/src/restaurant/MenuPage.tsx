import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { restaurantOperationsApi } from '../api/restaurantOperations'
import { ApiError } from '../api/client'
import { queryKeys } from '../api/queryKeys'
import { ErrorState } from '../components/States'
import { formatMoney } from '../utils/money'
import { useRestaurantContext } from './RestaurantContext'
import { MutationMessage, PageHeader, Panel, Status } from './shared'
import type { ManagedCategory, ManagedItem } from '../api/contracts'

const categorySchema = z.object({ name: z.string().trim().min(1).max(120), description: z.string().max(2000) })
const itemSchema = z.object({ name: z.string().trim().min(1).max(120), description: z.string().max(2000), basePrice: z.string().regex(/^\d{1,10}(\.\d{1,2})?$/, 'Use a non-negative amount with up to 2 decimals'), available: z.boolean() })
type CategoryForm = z.infer<typeof categorySchema>
type ItemForm = z.infer<typeof itemSchema>

export function MenuManagementPage() {
  const { selected } = useRestaurantContext()
  return <MenuWorkspace key={selected.restaurantId} />
}

function MenuWorkspace() {
  const { selected } = useRestaurantContext()
  const client = useQueryClient()
  const menu = useQuery({ queryKey: queryKeys.menu(selected.restaurantId), queryFn: () => restaurantOperationsApi.menu(selected.restaurantId), retry: false })
  const categories = useQuery({ queryKey: queryKeys.categories(selected.restaurantId), queryFn: () => restaurantOperationsApi.categories(selected.restaurantId), enabled: menu.isSuccess })
  const [openCategory, setOpenCategory] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [editingCategory, setEditingCategory] = useState<{ category: ManagedCategory; version: number } | null>(null)
  const [editingItem, setEditingItem] = useState<{ item: ManagedItem; version: number } | null>(null)
  const categoryForm = useForm<CategoryForm>({ resolver: zodResolver(categorySchema), defaultValues: { name: '', description: '' } })
  const itemForm = useForm<ItemForm>({ resolver: zodResolver(itemSchema), defaultValues: { name: '', description: '', basePrice: '', available: true } })

  const createMenu = useMutation({ mutationFn: () => restaurantOperationsApi.createMenu(selected.restaurantId, `${selected.restaurantName} menu`), onSuccess: () => void client.invalidateQueries({ queryKey: queryKeys.menu(selected.restaurantId) }) })
  const addCategory = useMutation({ mutationFn: (value: CategoryForm) => { if (editingCategory) return restaurantOperationsApi.updateCategory(selected.restaurantId, editingCategory.category.id, { ...value, active: editingCategory.category.active, version: editingCategory.version }); if (categories.data?.version == null) throw new Error('Category version is unavailable'); return restaurantOperationsApi.createCategory(selected.restaurantId, { ...value, version: categories.data.version }) }, onSuccess: () => { setEditingCategory(null); categoryForm.reset(); void client.invalidateQueries({ queryKey: queryKeys.categories(selected.restaurantId) }) }, onError: async (error) => { if ((error as { status?: number }).status === 409) { await categories.refetch(); if (editingCategory) { try { const snapshot = await restaurantOperationsApi.category(selected.restaurantId, editingCategory.category.id); setEditingCategory({ category: snapshot.data, version: snapshot.version }); categoryForm.reset({ name: snapshot.data.name, description: snapshot.data.description ?? '' }) } catch { setEditingCategory(null) } } } } })
  const selectedItems = useQuery({
    queryKey: queryKeys.itemPage(selected.restaurantId, categoryId, 0),
    queryFn: () => restaurantOperationsApi.items(selected.restaurantId, categoryId),
    enabled: Boolean(categoryId),
  })
  const addItem = useMutation({ mutationFn: (value: ItemForm) => { if (editingItem) return restaurantOperationsApi.updateItem(selected.restaurantId, editingItem.item.id, { ...value, active: editingItem.item.active, version: editingItem.version }); if (selectedItems?.data?.version == null) throw new Error('Item version is unavailable'); return restaurantOperationsApi.createItem(selected.restaurantId, categoryId, { ...value, version: selectedItems.data.version }) }, onSuccess: () => { setEditingItem(null); itemForm.reset(); void client.invalidateQueries({ queryKey: queryKeys.items(selected.restaurantId, categoryId) }); void client.invalidateQueries({ queryKey: ['restaurant-operations', selected.restaurantId, 'branches'] }) }, onError: async (error) => { if ((error as { status?: number }).status === 409) { await selectedItems?.refetch(); if (editingItem) { try { const snapshot = await restaurantOperationsApi.item(selected.restaurantId, editingItem.item.id); setEditingItem({ item: snapshot.data, version: snapshot.version }); itemForm.reset({ name: snapshot.data.name, description: snapshot.data.description ?? '', basePrice: String(snapshot.data.basePrice), available: snapshot.data.available }) } catch { setEditingItem(null) } } } } })
  const reorderCategories = useMutation({ mutationFn: ({ ids, version }: { ids: string[]; version: number }) => restaurantOperationsApi.reorderCategories(selected.restaurantId, ids, version), onSuccess: () => void client.invalidateQueries({ queryKey: queryKeys.categories(selected.restaurantId) }), onError: (error) => { if ((error as { status?: number }).status === 409) void categories.refetch() } })
  const move = (ids: string[], index: number, delta: number) => { const result = [...ids]; const target = index + delta; if (target < 0 || target >= result.length) return ids; [result[index], result[target]] = [result[target], result[index]]; return result }
  const beginCategoryEdit = async (category: ManagedCategory) => { const snapshot = await restaurantOperationsApi.category(selected.restaurantId, category.id); setEditingCategory({ category: snapshot.data, version: snapshot.version }); categoryForm.reset({ name: snapshot.data.name, description: snapshot.data.description ?? '' }) }
  const beginItemEdit = async (item: ManagedItem) => { const snapshot = await restaurantOperationsApi.item(selected.restaurantId, item.id); setCategoryId(item.categoryId); setEditingItem({ item: snapshot.data, version: snapshot.version }); itemForm.reset({ name: snapshot.data.name, description: snapshot.data.description ?? '', basePrice: String(snapshot.data.basePrice), available: snapshot.data.available }) }
  if (menu.isPending) return <><PageHeader title="Menu" /><Panel>Loading menu…</Panel></>
  if (menu.isError) return <><PageHeader eyebrow="Owner workspace" title="Menu" description="Create the restaurant menu before adding categories and items." /><Panel><MutationMessage error={createMenu.error} /><button className="primary-button" onClick={() => createMenu.mutate()} disabled={createMenu.isPending}>{createMenu.isPending ? 'Creating…' : 'Create menu'}</button></Panel></>
  return <><PageHeader eyebrow="Owner workspace" title={menu.data.name} description="Restaurant defaults are managed here. Branch-specific values stay visibly separate below." />
    <div className="ops-split"><Panel title={editingCategory ? 'Edit category' : 'Add category'}><form className="ops-form" onSubmit={categoryForm.handleSubmit((value) => addCategory.mutate(value))} noValidate><label>Name<input {...categoryForm.register('name')} aria-invalid={Boolean(categoryForm.formState.errors.name)} aria-describedby={categoryForm.formState.errors.name ? 'category-name-error' : undefined} /></label>{categoryForm.formState.errors.name && <span id="category-name-error" className="field-error">{categoryForm.formState.errors.name.message}</span>}<label>Description<textarea rows={3} {...categoryForm.register('description')} /></label><MutationMessage error={addCategory.error} /><button className="primary-button" disabled={addCategory.isPending || (!editingCategory && categories.data?.version == null)}>{editingCategory ? 'Save category' : 'Add category'}</button>{editingCategory && <button type="button" onClick={() => { setEditingCategory(null); categoryForm.reset() }}>Cancel</button>}</form></Panel>
    <Panel title={editingItem ? 'Edit menu item' : 'Add menu item'}><form className="ops-form" onSubmit={itemForm.handleSubmit((value) => addItem.mutate(value))} noValidate><label>Category<select value={categoryId} onChange={(event) => setCategoryId(event.target.value)} required disabled={Boolean(editingItem)}><option value="">Choose category</option>{categories.data?.items.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}</select></label><label>Name<input {...itemForm.register('name')} aria-invalid={Boolean(itemForm.formState.errors.name)} aria-describedby={itemForm.formState.errors.name ? 'item-name-error' : undefined} /></label>{itemForm.formState.errors.name && <span id="item-name-error" className="field-error">{itemForm.formState.errors.name.message}</span>}<label>Description<textarea rows={2} {...itemForm.register('description')} /></label><label>Base price (EGP)<input inputMode="decimal" {...itemForm.register('basePrice')} aria-invalid={Boolean(itemForm.formState.errors.basePrice)} aria-describedby={itemForm.formState.errors.basePrice ? 'item-price-error' : undefined} /></label>{itemForm.formState.errors.basePrice && <span id="item-price-error" className="field-error">{itemForm.formState.errors.basePrice.message}</span>}<label className="check-label"><input type="checkbox" {...itemForm.register('available')} /> Available by default</label><MutationMessage error={addItem.error} /><button className="primary-button" disabled={addItem.isPending || !categoryId || (!editingItem && selectedItems?.data?.version == null)}>{editingItem ? 'Save item' : 'Add item'}</button>{editingItem && <button type="button" onClick={() => { setEditingItem(null); itemForm.reset() }}>Cancel</button>}</form></Panel></div>
    <MutationMessage error={reorderCategories.error} />
    <div className="ops-card-list">
      {categories.data?.items.map((category, index, siblings) => {
        const isOpen = openCategory === category.id
        return (
          <Panel key={category.id} title={category.name} actions={
            <div className="ops-row-actions">
              <Status value={category.active ? 'ACTIVE' : 'INACTIVE'} />
              <button onClick={() => void beginCategoryEdit(category)}>Edit</button>
              <button disabled={index === 0 || reorderCategories.isPending}
                onClick={() => reorderCategories.mutate({ ids: move(siblings.map((item) => item.id), index, -1), version: categories.data!.version })}>
                Move up
              </button>
              <button disabled={index === siblings.length - 1 || reorderCategories.isPending}
                onClick={() => reorderCategories.mutate({ ids: move(siblings.map((item) => item.id), index, 1), version: categories.data!.version })}>
                Move down
              </button>
            </div>
          }>
            <p>{category.description}</p>
            <button type="button" aria-expanded={isOpen}
              onClick={() => setOpenCategory(isOpen ? '' : category.id)}>
              {isOpen ? 'Hide items' : 'Show items'} <span className="sr-only">for {category.name}</span>
            </button>
            {isOpen && <CategoryItems categoryId={category.id} onEdit={beginItemEdit} />}
          </Panel>
        )
      })}
    </div>
    <BranchOverrides />
  </>
}


type PageInfo = { page: number; size: number; total: number }

function MenuPager({ data, onPage }: { data: PageInfo; onPage: (page: number) => void }) {
  if (data.total <= data.size) return null
  const lastPage = Math.ceil(data.total / data.size)
  return (
    <nav className="ops-row-actions" aria-label="Menu pagination">
      <button disabled={data.page === 0} onClick={() => onPage(data.page - 1)}>Previous</button>
      <span>Page {data.page + 1} of {lastPage}</span>
      <button disabled={data.page + 1 >= lastPage} onClick={() => onPage(data.page + 1)}>Next</button>
    </nav>
  )
}

function CategoryItems({ categoryId, onEdit }: { categoryId: string; onEdit: (item: ManagedItem) => Promise<void> }) {
  const { selected: { restaurantId } } = useRestaurantContext()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const items = useQuery({
    queryKey: queryKeys.itemPage(restaurantId, categoryId, page),
    queryFn: () => restaurantOperationsApi.items(restaurantId, categoryId, page),
  })
  const move = useMutation({
    mutationFn: ({ id, direction, version }: { id: string; direction: 'UP' | 'DOWN'; version: number }) =>
      restaurantOperationsApi.moveItem(restaurantId, categoryId, id, direction, version),
    onSuccess: async () => {
      await Promise.all([
        client.invalidateQueries({ queryKey: queryKeys.items(restaurantId, categoryId) }),
        client.invalidateQueries({ queryKey: queryKeys.categories(restaurantId) }),
        client.invalidateQueries({ queryKey: ['restaurant-operations', restaurantId, 'branches'] }),
      ])
    },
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
              <button onClick={() => void onEdit(item)}>Edit item</button>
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

function BranchOverrides() {
  const { selected } = useRestaurantContext()
  const [preferredBranchId, setPreferredBranchId] = useState('')
  const branchId = selected.branches.find(({ branchId }) => branchId === preferredBranchId)?.branchId
    ?? selected.branches[0]?.branchId
  return (
    <Panel title="Branch overrides" actions={
      <select aria-label="Override branch" value={branchId ?? ''} onChange={(event) => setPreferredBranchId(event.target.value)}>
        {selected.branches.map((branch) => <option key={branch.branchId} value={branch.branchId}>{branch.branchName}</option>)}
      </select>
    }>
      {branchId ? <OverrideItems key={branchId} branchId={branchId} /> : <p>Add a branch to manage overrides.</p>}
    </Panel>
  )
}

type OverrideDraft = { id: string; price: string; available: string; version: number }

function OverrideItems({ branchId }: { branchId: string }) {
  const { selected: { restaurantId } } = useRestaurantContext()
  const client = useQueryClient()
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<OverrideDraft | null>(null)
  const effective = useQuery({
    queryKey: queryKeys.branchOverridePage(restaurantId, branchId, page),
    queryFn: () => restaurantOperationsApi.effectiveItems(restaurantId, branchId, page),
  })
  const refresh = async () => {
    await Promise.all([
      client.invalidateQueries({ queryKey: queryKeys.branchOverrides(restaurantId, branchId) }),
      client.invalidateQueries({ queryKey: queryKeys.categories(restaurantId) }),
    ])
  }
  const save = useMutation({
    mutationFn: (draft: OverrideDraft) => restaurantOperationsApi.setOverride(restaurantId, branchId, draft.id, {
      price: draft.price || null,
      available: draft.available === '' ? null : draft.available === 'true',
      version: draft.version,
    }),
    onSuccess: async () => {
      setEditing(null)
      await refresh()
    },
    onError: async (error, draft) => {
      if (error instanceof ApiError && error.status === 409) {
        const { data } = await effective.refetch()
        setEditing((current) => current?.id === draft.id && data?.items.some((item) => item.id === draft.id)
          ? { ...current, version: data.version } : null)
      }
    },
  })
  const remove = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) =>
      restaurantOperationsApi.removeOverride(restaurantId, branchId, id, version),
    onSuccess: async (_, { id }) => {
      setEditing((current) => current?.id === id ? null : current)
      await refresh()
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return effective.refetch()
    },
  })

  if (effective.isPending) return <p role="status">Loading branch items…</p>
  if (effective.isError) return <ErrorState title="Branch items could not be loaded" onRetry={() => void effective.refetch()} />
  const data = effective.data
  const pending = save.isPending || remove.isPending

  return (
    <>
      <MutationMessage error={remove.error} />
      <div className="menu-items">
        {data.items.length === 0 && <p>This branch has no menu items.</p>}
        {data.items.map((item) => (
          <article key={item.id}>
            <div>
              <h3>{item.name}</h3>
              <p>Restaurant default: {formatMoney(item.basePrice)} · {item.baseAvailable ? 'available' : 'unavailable'}</p>
              <p>Branch override: {item.priceOverride == null ? 'No price override' : formatMoney(item.priceOverride)} · {item.availabilityOverride == null ? 'No availability override' : item.availabilityOverride ? 'available' : 'unavailable'}</p>
            </div>
            <div>
              <strong>Effective: {formatMoney(item.effectivePrice)}</strong>
              <div className="ops-row-actions">
                <button disabled={pending} onClick={() => {
                  save.reset()
                  setEditing({
                    id: item.id,
                    price: item.priceOverride == null ? '' : String(item.priceOverride),
                    available: item.availabilityOverride == null ? '' : String(item.availabilityOverride),
                    version: data.version,
                  })
                }}>Edit override</button>
                {(item.priceOverride != null || item.availabilityOverride != null) &&
                  <button disabled={pending} onClick={() => remove.mutate({ id: item.id, version: data.version })}>Reset</button>}
              </div>
            </div>
          </article>
        ))}
        <MenuPager data={data} onPage={(next) => { setEditing(null); setPage(next) }} />
      </div>
      {editing && (
        <form className="inline-editor" onSubmit={(event) => { event.preventDefault(); save.mutate(editing) }}>
          <label>Branch price (EGP)
            <input inputMode="decimal" value={editing.price} onChange={(event) => setEditing({ ...editing, price: event.target.value })} />
          </label>
          <label>Branch availability
            <select value={editing.available} onChange={(event) => setEditing({ ...editing, available: event.target.value })}>
              <option value="">Use default</option><option value="true">Available</option><option value="false">Unavailable</option>
            </select>
          </label>
          <MutationMessage error={save.error} />
          <button className="primary-button" disabled={pending}>Save override</button>
          <button type="button" disabled={pending} onClick={() => setEditing(null)}>Cancel</button>
        </form>
      )}
    </>
  )
}
