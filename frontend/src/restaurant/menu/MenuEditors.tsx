import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { ApiError } from '../../api/client'
import { ErrorState } from '../../components/States'
import { MutationMessage, Panel } from '../shared'
import { menuApi } from './api'
import type { ManagedCategory } from './contracts'
import { menuKeys, refreshMenu } from './queryKeys'

const categorySchema = z.object({
  name: z.string().trim().min(1).max(120),
  description: z.string().max(2000),
})
const itemSchema = categorySchema.extend({
  basePrice: z.string().regex(/^\d{1,10}(\.\d{1,2})?$/, 'Use a non-negative amount with up to 2 decimals'),
  available: z.boolean(),
})

type CategoryFields = z.infer<typeof categorySchema>
type ItemFields = z.infer<typeof itemSchema>
const emptyCategory: CategoryFields = { name: '', description: '' }
const emptyItem: ItemFields = { ...emptyCategory, basePrice: '', available: true }

type EditorProps = { restaurantId: string; editingId: string | null; onClose: () => void }

export function CategoryEditor({ restaurantId, editingId, version, onClose }: EditorProps & { version?: number }) {
  const client = useQueryClient()
  const snapshot = useQuery({
    queryKey: menuKeys.category(restaurantId, editingId),
    queryFn: () => menuApi.category(restaurantId, editingId!),
    enabled: editingId !== null,
    staleTime: 0,
  })
  const category = snapshot.data?.data
  const form = useForm<CategoryFields>({
    resolver: zodResolver(categorySchema),
    values: category ? { name: category.name, description: category.description ?? '' } : emptyCategory,
  })
  const currentVersion = editingId ? snapshot.data?.version : version
  const save = useMutation({
    mutationFn: (fields: CategoryFields) => {
      if (currentVersion == null) throw new Error('Category version is unavailable')
      const input = { ...fields, version: currentVersion }
      if (category) return menuApi.updateCategory(restaurantId, category.id, { ...input, active: category.active })
      return menuApi.createCategory(restaurantId, input)
    },
    onSuccess: async () => {
      form.reset(emptyCategory)
      onClose()
      await refreshMenu(client, restaurantId)
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return refreshMenu(client, restaurantId)
    },
  })
  const nameError = form.formState.errors.name

  return (
    <Panel title={editingId ? 'Edit category' : 'Add category'}>
      {editingId && snapshot.isPending && <p role="status">Loading category…</p>}
      {editingId && snapshot.isError && <ErrorState title="Category could not be loaded" onRetry={() => void snapshot.refetch()} />}
      <form className="ops-form" onSubmit={form.handleSubmit((value) => save.mutate(value))} noValidate>
        <label>Name<input {...form.register('name')} aria-invalid={Boolean(nameError)}
          aria-describedby={nameError ? 'category-name-error' : undefined} /></label>
        {nameError && <span id="category-name-error" className="field-error">{nameError.message}</span>}
        <label>Description<textarea rows={3} {...form.register('description')} /></label>
        <MutationMessage error={save.error} />
        <button className="primary-button" disabled={save.isPending || currentVersion === undefined || snapshot.isFetching}>
          {editingId ? 'Save category' : 'Add category'}
        </button>
        {editingId && <button type="button" disabled={save.isPending} onClick={onClose}>Cancel</button>}
      </form>
    </Panel>
  )
}

type ItemEditorProps = EditorProps & {
  categoryId: string
  categories: ManagedCategory[]
  onCategoryChange: (id: string) => void
}

export function ItemEditor({ restaurantId, editingId, onClose, categoryId, categories, onCategoryChange }: ItemEditorProps) {
  const client = useQueryClient()
  const collection = useQuery({
    queryKey: menuKeys.itemPage(restaurantId, categoryId, 0),
    queryFn: () => menuApi.items(restaurantId, categoryId),
    enabled: Boolean(categoryId) && !editingId,
  })
  const snapshot = useQuery({
    queryKey: menuKeys.item(restaurantId, editingId),
    queryFn: () => menuApi.item(restaurantId, editingId!),
    enabled: editingId !== null,
    staleTime: 0,
  })
  const item = snapshot.data?.data
  const form = useForm<ItemFields>({
    resolver: zodResolver(itemSchema),
    values: item ? {
      name: item.name, description: item.description ?? '', basePrice: String(item.basePrice), available: item.available,
    } : emptyItem,
  })
  const currentVersion = editingId ? snapshot.data?.version : collection.data?.version
  const save = useMutation({
    mutationFn: (fields: ItemFields) => {
      if (!categoryId || currentVersion == null) throw new Error('Item version is unavailable')
      const input = { ...fields, version: currentVersion }
      if (item) return menuApi.updateItem(restaurantId, item.id, { ...input, active: item.active })
      return menuApi.createItem(restaurantId, categoryId, input)
    },
    onSuccess: async () => {
      form.reset(emptyItem)
      onClose()
      await refreshMenu(client, restaurantId)
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) return refreshMenu(client, restaurantId)
    },
  })
  const { name, basePrice } = form.formState.errors

  return (
    <Panel title={editingId ? 'Edit menu item' : 'Add menu item'}>
      {editingId && snapshot.isPending && <p role="status">Loading item…</p>}
      {editingId && snapshot.isError && <ErrorState title="Item could not be loaded" onRetry={() => void snapshot.refetch()} />}
      {!editingId && collection.isError && <ErrorState title="Item list could not be loaded" onRetry={() => void collection.refetch()} />}
      <form className="ops-form" onSubmit={form.handleSubmit((value) => save.mutate(value))} noValidate>
        <label>Category
          <select value={categoryId} onChange={(event) => onCategoryChange(event.target.value)} required disabled={Boolean(editingId) || save.isPending}>
            <option value="">Choose category</option>
            {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
          </select>
        </label>
        <label>Name<input {...form.register('name')} aria-invalid={Boolean(name)} aria-describedby={name ? 'item-name-error' : undefined} /></label>
        {name && <span id="item-name-error" className="field-error">{name.message}</span>}
        <label>Description<textarea rows={2} {...form.register('description')} /></label>
        <label>Base price (EGP)<input inputMode="decimal" {...form.register('basePrice')}
          aria-invalid={Boolean(basePrice)} aria-describedby={basePrice ? 'item-price-error' : undefined} /></label>
        {basePrice && <span id="item-price-error" className="field-error">{basePrice.message}</span>}
        <label className="check-label"><input type="checkbox" {...form.register('available')} /> Available by default</label>
        <MutationMessage error={save.error} />
        <button className="primary-button" disabled={save.isPending || !categoryId || currentVersion === undefined || snapshot.isFetching}>
          {editingId ? 'Save item' : 'Add item'}
        </button>
        {editingId && <button type="button" disabled={save.isPending} onClick={onClose}>Cancel</button>}
      </form>
    </Panel>
  )
}
