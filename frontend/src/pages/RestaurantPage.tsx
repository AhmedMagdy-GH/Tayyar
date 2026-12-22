import { useState } from 'react'
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, Check, ChevronDown, Clock3, Info, MapPin, Minus, Plus, ShoppingBag, Star } from 'lucide-react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '../api/client'
import { cartApi, type AddCartItemInput } from '../api/cart'
import { discoveryApi, MenuVersionChanged } from '../api/discovery'
import type { Branch, Cart, Menu, MenuItem, Restaurant } from '../api/contracts'
import { safeErrorMessage } from '../api/errors'
import { queryKeys } from '../api/queryKeys'
import { reviewApi } from '../api/reviews'
import { AppHeader } from '../components/AppHeader'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { FoodArt } from '../components/FoodArt'
import { FavoriteButton } from '../components/FavoriteButton'
import { DemoNotice, ErrorState } from '../components/States'
import { demoBranch, demoMenu, demoPresentation, demoRestaurants } from '../demo/data'
import { useAddresses, useCart, useCurrentUser } from '../hooks/useCustomer'
import { formatMoney } from '../utils/money'
import { nextPage } from '../utils/pagination'
import { BrowseMenuCategory } from './BrowseMenuCategory'

const initialMenuPage: { page: number; version?: number } = { page: 0 }

function QuantityControl({ name, quantity, available, pending, demo, supportsCheckout, onChange }: { name: string; quantity: number; available: boolean; pending: boolean; demo: boolean; supportsCheckout: boolean; onChange: (value: number) => void }) {
  if (!available) return <span className="sold-out">Sold out</span>
  if (demo) return <button type="button" className="add-button add-button--disabled" disabled title="Demo menu items are not connected to the Cart API" aria-label={`${name} is preview-only`}><Plus size={19} /></button>
  if (!supportsCheckout) return <span className="sold-out">Ordering unavailable</span>
  if (!quantity) return <button type="button" className="add-button" disabled={pending} onClick={() => onChange(1)} aria-label={`Add ${name} to cart`}><Plus size={19} /></button>
  return <div className="quantity-control" aria-label={`${name} quantity ${quantity}`}><button type="button" disabled={pending} onClick={() => onChange(quantity - 1)} aria-label={`Decrease ${name} quantity`}><Minus size={16} /></button><strong>{quantity}</strong><button type="button" disabled={pending || quantity >= 99} onClick={() => onChange(quantity + 1)} aria-label={`Increase ${name} quantity`}><Plus size={16} /></button></div>
}

function MenuCard({ item, currency, quantity, pending, demo, supportsCheckout, onChange, index }: { item: MenuItem; currency: string; quantity: number; pending: boolean; demo: boolean; supportsCheckout: boolean; onChange: (value: number) => void; index: number }) {
  const art = (['burger', 'pizza', 'egyptian', 'breakfast'] as const)[index % 4]
  return <article className={`menu-card ${item.effectiveAvailability ? '' : 'menu-card--unavailable'}`}>
    <div className="menu-card__copy"><h3>{item.name}</h3><p>{item.description || 'Prepared fresh to order.'}</p><strong>{formatMoney(item.effectivePrice, currency)}</strong></div>
    <div className="menu-card__visual"><FoodArt art={art} label={`${item.name} fallback artwork`} /><QuantityControl name={item.name} quantity={quantity} available={item.effectiveAvailability} pending={pending} demo={demo} supportsCheckout={supportsCheckout} onChange={onChange} /></div>
  </article>
}

function OrderPreview({ cart, currentBranchId, authenticated }: { cart?: Cart; currentBranchId: string; authenticated: boolean }) {
  const count = cart?.items.reduce((total, item) => total + item.quantity, 0) ?? 0
  const matches = cart?.branch.id === currentBranchId
  return <aside className="order-preview"><span className="order-preview__icon"><ShoppingBag size={22} /></span><h2>{cart ? 'Your cart' : 'Your cart is empty'}</h2>{cart ? <>{!matches && <p>Items are currently from {cart.branch.restaurantName} · {cart.branch.name}.</p>}{matches && <p>{count} {count === 1 ? 'item' : 'items'} from this menu</p>}<div><span>Subtotal</span><strong>{formatMoney(cart.merchandiseSubtotal, cart.currency)}</strong></div><Link className="order-preview__link" to="/cart">Review cart</Link><small>Cart contents and prices are loaded from Tayyar.</small></> : <><p>Add something delicious to get started.</p><small>{authenticated ? 'Cart data is kept by the Tayyar server.' : 'Sign in is required before an item can be added.'}</small></>}</aside>
}

export function RestaurantPage() {
  const { restaurantId = '' } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const demo = new URLSearchParams(window.location.search).get('demo') === 'true'
  const [chosenBranchId, setChosenBranchId] = useState('')
  const [actionError, setActionError] = useState('')
  const [replacement, setReplacement] = useState<AddCartItemInput | null>(null)
  const session = useCurrentUser()
  const customer = session.data?.roles.includes('CUSTOMER') ?? false
  const orderingAllowed = !session.data || customer
  const addresses = useAddresses(customer)
  const defaultAddressId = customer ? addresses.data?.items.find((address) => address.isDefault)?.id : undefined
  const cartQuery = useCart(customer)
  const cart = customer ? cartQuery.data : undefined

  const restaurantQuery = useQuery({ queryKey: ['restaurant', restaurantId], queryFn: () => discoveryApi.restaurant(restaurantId), enabled: !demo && Boolean(restaurantId) })
  const branchesQuery = useInfiniteQuery({
    queryKey: ['restaurant-branches', restaurantId, defaultAddressId],
    queryFn: ({ pageParam }) => discoveryApi.branches(restaurantId, { addressId: defaultAddressId, page: pageParam }),
    initialPageParam: 0,
    getNextPageParam: nextPage,
    enabled: !demo && Boolean(restaurantId),
  })
  const restaurant: Restaurant | undefined = demo ? (demoRestaurants.find((entry) => entry.id === restaurantId) ?? demoRestaurants[0]) : restaurantQuery.data
  const branches: Branch[] = demo ? [demoBranch] : (branchesQuery.data?.pages.flatMap((page) => page.items) ?? [])
  const branch = branches.find((entry) => entry.id === chosenBranchId)
    ?? branches.find((entry) => entry.supportsCheckout)
    ?? branches[0]
  const branchId = branch?.id ?? ''
  const openNow = branch?.openNow ?? restaurant?.openNow ?? false
  const availability = branch?.state === 'PAUSED' ? 'Paused' : openNow ? 'Open now' : 'Closed'
  const menuKey = ['restaurant-menu', restaurantId, branchId] as const
  const menuQuery = useInfiniteQuery({
    queryKey: menuKey,
    queryFn: ({ pageParam }) => discoveryApi.menu(restaurantId, branchId, {
      page: pageParam.page, expectedVersion: pageParam.version,
    }),
    initialPageParam: initialMenuPage,
    getNextPageParam: (menu) => {
      const page = nextPage(menu.categories)
      return page === undefined ? undefined : { page, version: menu.version }
    },
    enabled: !demo && Boolean(branchId),
    retry: false,
  })
  const menuChanged = menuQuery.error instanceof MenuVersionChanged
  const menu: Menu | undefined = demo ? demoMenu : menuQuery.data?.pages[0]
  const visibleCategories = demo ? demoMenu.categories.items
    : Array.from(new Map(menuQuery.data?.pages.flatMap((page) => page.categories.items.map((category) => [category.id, category] as const))).values())
  const reviewsQuery = useQuery({ queryKey: queryKeys.publicReviews(restaurantId, 0), queryFn: () => reviewApi.publicForRestaurant(restaurantId), enabled: !demo && Boolean(restaurantId), retry: false })
  const presentation = demo ? demoPresentation[restaurant?.id ?? ''] : undefined

  function reloadMenu() {
    void queryClient.resetQueries({ queryKey: menuKey, exact: true })
  }

  function storeCart(next: Cart | null) {
    queryClient.setQueryData(queryKeys.cart, next)
    setActionError('')
  }

  const add = useMutation({
    mutationFn: (input: AddCartItemInput) => cartApi.add(input),
    onSuccess: storeCart,
    onError: (error, input) => {
      if (error instanceof ApiError && error.body?.code === 'DELIVERY_MODEL_UNAVAILABLE') {
        setActionError('This branch cannot fulfill orders through Tayyar yet.')
        void branchesQuery.refetch()
        return
      }
      const branchConflict = error instanceof ApiError && error.status === 409 && (cart?.branch.id !== input.branchId || error.body?.message?.includes('another branch'))
      if (branchConflict && cart) setReplacement(input)
      else { setActionError(safeErrorMessage(error, 'This item could not be added.')); void cartQuery.refetch() }
    },
  })
  const replace = useMutation({
    mutationFn: (input: AddCartItemInput) => cartApi.replace({ ...input, cartId: cart!.id, cartVersion: cart!.version }),
    onSuccess: (next) => { storeCart(next); setReplacement(null) },
    onError: (error) => { setActionError(safeErrorMessage(error, 'The cart could not be replaced.')); setReplacement(null); void cartQuery.refetch() },
  })
  const update = useMutation({
    mutationFn: ({ lineId, quantity, itemVersion }: { lineId: string; quantity: number; itemVersion: number }) => quantity === 0 ? cartApi.remove(lineId, { cartId: cart!.id, cartVersion: cart!.version, itemVersion }) : cartApi.update(lineId, { quantity, cartId: cart!.id, cartVersion: cart!.version, itemVersion }),
    onSuccess: storeCart,
    onError: (error) => { setActionError(safeErrorMessage(error, 'The cart changed. It has been refreshed.')); void cartQuery.refetch() },
  })

  function changeItem(item: MenuItem, quantity: number) {
    if (demo || !orderingAllowed || !branch?.supportsCheckout) return
    if (!session.data) { navigate('/login', { state: { from: `${location.pathname}${location.search}` } }); return }
    const line = cart?.branch.id === branchId ? cart.items.find((entry) => entry.menuItemId === item.id) : undefined
    if (line) update.mutate({ lineId: line.id, quantity, itemVersion: line.version })
    else add.mutate({ branchId, menuItemId: item.id, quantity, cartId: cart?.id, cartVersion: cart?.version })
  }

  if (!demo && (restaurantQuery.isPending || branchesQuery.isPending)) return <div className="restaurant-loading"><span className="loader" /><p>Preparing the menu…</p></div>
  if (!demo && (restaurantQuery.isError || (branchesQuery.isError && !branchesQuery.data))) return <div className="shell standalone-state"><ErrorState title="We couldn’t load this restaurant" onRetry={() => { void restaurantQuery.refetch(); void branchesQuery.refetch() }} /></div>
  if (!restaurant) return <div className="shell standalone-state"><ErrorState title="Restaurant not found" /></div>

  const cartCount = cart?.items.reduce((total, item) => total + item.quantity, 0) ?? 0
  return <div className="page-shell restaurant-page">
    <AppHeader demo={demo} />
    <main>
      {demo && <div className="shell notice-wrap"><DemoNotice /></div>}
      <section className="restaurant-hero"><div className="shell restaurant-hero__canvas"><Link className="back-link" to={demo ? '/?demo=true' : '/'}><ArrowLeft size={17} /> All restaurants</Link><FoodArt art={presentation?.art} label={`${restaurant.name} fallback hero artwork`} /><div className="restaurant-hero__actions"><FavoriteButton className="restaurant-favorite-button" restaurantId={restaurant.id} restaurantName={restaurant.name} demo={demo} /></div></div></section>
      <section className="restaurant-summary shell" aria-labelledby="restaurant-name"><div className="restaurant-summary__main"><div className="restaurant-summary__title"><div><span className="open-badge">{openNow && <Check size={13} />}{availability}</span><h1 id="restaurant-name">{restaurant.name}</h1><p>{presentation?.cuisine ?? restaurant.description}</p></div>{presentation?.rating && <div className="large-rating"><Star size={19} fill="currentColor" /><strong>{presentation.rating}</strong><span>{presentation.ratingCount} ratings</span></div>}</div><div className="restaurant-facts"><span><Clock3 size={18} /><strong>{branch?.etaMinMinutes && branch?.etaMaxMinutes ? `${branch.etaMinMinutes}–${branch.etaMaxMinutes} min` : restaurant.minimumEtaMinutes ? `${restaurant.minimumEtaMinutes}+ min` : 'ETA at checkout'}</strong><small>Delivery time</small></span><span><ShoppingBag size={18} /><strong>{branch?.deliveryFee === 0 ? 'Free' : branch?.deliveryFee != null ? formatMoney(branch.deliveryFee, branch.currency) : restaurant.minimumDeliveryFee != null ? formatMoney(restaurant.minimumDeliveryFee, restaurant.currency) : 'At checkout'}</strong><small>Delivery fee</small></span><span><Info size={18} /><strong>{branch?.minimumOrder != null ? formatMoney(branch.minimumOrder, branch.currency) : restaurant.minimumOrder != null ? formatMoney(restaurant.minimumOrder, restaurant.currency) : 'No minimum'}</strong><small>Minimum order</small></span></div></div><label className="branch-selector"><MapPin size={19} /><span><small>Ordering from</small><select value={branchId} onChange={(event) => setChosenBranchId(event.target.value)} disabled={branches.length < 2}>{branches.length ? branches.map((entry) => <option key={entry.id} value={entry.id}>{entry.name} · {entry.city}</option>) : <option>No branch available</option>}</select></span><ChevronDown size={17} /></label></section>
      {visibleCategories.length > 0 && <nav className="menu-tabs" aria-label="Menu categories"><div className="shell">{visibleCategories.map((category, index) => <a key={category.id} href={`#category-${category.id}`} className={index === 0 ? 'is-active' : ''}>{category.name}</a>)}</div></nav>}
      <div className="shell menu-layout"><div className="menu-content">
        {!demo && branch && !branch.supportsCheckout && <p className="cart-alert">This branch cannot fulfill orders through Tayyar yet.</p>}
        {actionError && <div className="cart-alert cart-alert--error" role="alert"><Info size={18} /> {actionError}</div>}
        {!demo && branch && menuQuery.isPending && <div className="menu-loading"><span className="loader" /><p>Loading menu…</p></div>}
        {!demo && menuQuery.isError && !menu && <ErrorState title="We couldn’t load this menu" onRetry={() => void menuQuery.refetch()} />}
        {!branch && <div className="state-card"><MapPin size={28} /><h2>No branch is available</h2><p>This restaurant has no discoverable branches yet.</p></div>}
        {!demo && branchesQuery.hasNextPage && (
          <button className="secondary-button" disabled={branchesQuery.isFetching} onClick={() => void branchesQuery.fetchNextPage()}>
            {branchesQuery.isFetchingNextPage ? 'Loading branches…' : 'Load more branches'}
          </button>
        )}
        {branchesQuery.isFetchNextPageError && <p role="alert">More branches could not be loaded. Try again.</p>}
        {menu && visibleCategories.map((category, categoryIndex) => (
          <BrowseMenuCategory key={`${branchId}:${category.id}`} restaurantId={restaurantId} branchId={branchId}
            category={category} menuVersion={menu.version} index={categoryIndex} demo={demo} reloadMenu={reloadMenu}
            renderItem={(item, itemIndex) => {
              const line = cart?.branch.id === branchId ? cart.items.find((entry) => entry.menuItemId === item.id) : undefined
              return <MenuCard key={item.id} item={item} currency={menu.currency} index={itemIndex + categoryIndex}
                quantity={line?.quantity ?? 0} pending={add.isPending || update.isPending || replace.isPending}
                demo={demo} supportsCheckout={orderingAllowed && Boolean(branch?.supportsCheckout)} onChange={(value) => changeItem(item, value)} />
            }} />
        ))}
        {!demo && !menuChanged && menuQuery.hasNextPage && (
          <button className="secondary-button" disabled={menuQuery.isFetching} onClick={() => void menuQuery.fetchNextPage()}>
            {menuQuery.isFetchingNextPage ? 'Loading categories…' : 'Load more categories'}
          </button>
        )}
        {menuChanged ? (
          <div role="alert">
            <p>The restaurant updated this menu.</p>
            <button className="secondary-button" onClick={reloadMenu}>Reload menu</button>
          </div>
        ) : menuQuery.isFetchNextPageError && <p role="alert">More categories could not be loaded. Try again.</p>}
      </div>{orderingAllowed && <OrderPreview cart={cart ?? undefined} currentBranchId={branchId} authenticated={customer} />}</div>
      {!demo && reviewsQuery.data && <section className="shell public-reviews" aria-labelledby="reviews-heading"><header><div><span className="eyebrow">Verified orders</span><h2 id="reviews-heading">What customers say</h2></div><div className="review-summary"><Star size={18} fill="currentColor" /><strong>{reviewsQuery.data.ratingSummary.averageRating?.toFixed(1) ?? '—'}</strong><span>{reviewsQuery.data.ratingSummary.reviewCount} review{reviewsQuery.data.ratingSummary.reviewCount === 1 ? '' : 's'}</span></div></header>{reviewsQuery.data.items.length ? <div className="public-review-grid">{reviewsQuery.data.items.map((review) => <article key={review.id}><div aria-label={`${review.rating} out of 5 stars`}>{Array.from({ length: 5 }, (_, index) => <Star key={index} size={14} fill={index < review.rating ? 'currentColor' : 'none'} />)}</div><p>{review.comment || 'Rated without a written comment.'}</p><small>Verified Tayyar customer · {new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(new Date(review.createdAt))}</small></article>)}</div> : <p className="public-reviews__empty">No public reviews yet.</p>}</section>}
    </main>
    {!demo && cart && cartCount > 0 && <Link className="floating-cart" to="/cart"><span><b>{cartCount}</b><span>View cart</span></span><strong>{formatMoney(cart.merchandiseSubtotal, cart.currency)}</strong></Link>}
    {replacement && cart && <ConfirmDialog title="Replace your current cart?" description={`Your cart contains items from ${cart.branch.restaurantName} · ${cart.branch.name}. Replacing it will discard those items and start a cart from this branch.`} confirmLabel="Replace cart" cancelLabel="Keep current cart" pending={replace.isPending} onCancel={() => setReplacement(null)} onConfirm={() => replace.mutate(replacement)} />}
  </div>
}
