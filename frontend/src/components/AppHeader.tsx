import { useId, useRef, useState, type KeyboardEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Bell, Heart, LogOut, MapPin, Menu, Search, ShoppingBag, UserRound } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { addressApi } from '../api/addresses'
import { authApi } from '../api/auth'
import { endSession } from '../api/sessionCache'
import { queryKeys } from '../api/queryKeys'
import type { Zone } from '../api/contracts'
import { useAddresses, useCart, useCurrentUser, useUnreadNotifications } from '../hooks/useCustomer'
import { BrandLogo } from './BrandLogo'
import type { ZonePaging } from '../hooks/useDeliveryZones'
import { ZonePagingButton } from './ZonePagingButton'

type Props = {
  demo?: boolean
  zones?: Zone[]
  zonePaging?: ZonePaging
  zoneId?: string
  onZoneChange?: (id: string) => void
  search?: string
  onSearch?: (value: string) => void
  searchPlaceholder?: string
}

export function AppHeader({ demo = false, zones = [], zoneId, zonePaging, onZoneChange, search, onSearch, searchPlaceholder = 'Search restaurants, dishes, or cuisines' }: Props) {
  const session = useCurrentUser()
  const authenticated = Boolean(session.data)
  const customer = session.data?.roles.includes('CUSTOMER') ?? false
  const addresses = useAddresses(customer)
  const cart = useCart(customer)
  const unread = useUnreadNotifications(customer)
  const defaultAddress = addresses.data?.items.find((address) => address.isDefault)
  const [openNavigation, setOpenNavigation] = useState<'desktop' | 'mobile' | null>(null)
  const disclosureId = useId()
  const desktopTrigger = useRef<HTMLButtonElement>(null)
  const mobileTrigger = useRef<HTMLButtonElement>(null)
  const closeNavigation = () => setOpenNavigation(null)
  const toggleNavigation = (target: 'desktop' | 'mobile') =>
    setOpenNavigation((current) => current === target ? null : target)
  function handleNavigationKeyboard(event: KeyboardEvent) {
    if (event.key !== 'Escape' || !openNavigation) return
    event.preventDefault()
    event.stopPropagation()
    closeNavigation()
    const trigger = openNavigation === 'desktop' ? desktopTrigger : mobileTrigger
    trigger.current?.focus()
  }
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const location = useLocation()
  const returnPath = `${location.pathname}${location.search}`
  const defaultMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) => addressApi.setDefault(id, version),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeys.addresses }),
  })
  const logout = useMutation({
    mutationFn: authApi.logout,
    onSuccess: () => {
      endSession(queryClient)
      closeNavigation()
      navigate('/', { replace: true })
    },
  })
  const cartCount = cart.data?.items.reduce((total, item) => total + item.quantity, 0) ?? 0

  return <header className="app-header">
    <div className="shell app-header__inner" onKeyDown={handleNavigationKeyboard}>
      <BrandLogo demo={demo} />
      <div className="address-picker"><MapPin size={18} aria-hidden="true" />
        {customer ? <label><span>Deliver to</span><select aria-label="Saved delivery address" value={defaultAddress?.id ?? ''} onChange={(event) => { const selected = addresses.data?.items.find((entry) => entry.id === event.target.value); if (selected && !selected.isDefault) defaultMutation.mutate({ id: selected.id, version: selected.version }) }} disabled={addresses.isPending || defaultMutation.isPending}><option value="">{addresses.isPending ? 'Loading addresses…' : 'Choose saved address'}</option>{addresses.data?.items.map((address) => <option key={address.id} value={address.id}>{address.profile.label} · {address.profile.city}</option>)}</select></label>
          : <div>
            <label><span>Deliver to</span><select aria-label="Delivery area" value={zoneId ?? ''} onChange={(event) => onZoneChange?.(event.target.value)} disabled={!onZoneChange}><option value="">Choose delivery area</option>{zones.map((zone) => <option key={zone.id} value={zone.id}>{zone.name}, {zone.cityName}</option>)}</select></label>
            <ZonePagingButton paging={zonePaging} />
          </div>}
      </div>
      {onSearch && <label className="header-search"><Search size={18} aria-hidden="true" /><span className="sr-only">Search restaurants</span><input value={search} onChange={(event) => onSearch(event.target.value)} placeholder={searchPlaceholder} /></label>}
      <nav className="header-actions" aria-label="Account shortcuts">
        {session.isPending ? <span className="header-session-loading" role="status">Checking session…</span> : session.isError ? <button className="header-session-error" type="button" onClick={() => void session.refetch()}>Session unavailable · retry</button> : authenticated ? <>
          {customer && <><Link className="icon-button header-actions__secondary" to="/favorites" aria-label="Favorites" title="Favorites"><Heart size={19} /></Link>
          <Link className="notification-link" to="/notifications" aria-label={`Notifications${unread.data?.total ? `, ${unread.data.total} unread` : ''}`}><Bell size={18} />{Boolean(unread.data?.total) && <span>{unread.data!.total > 99 ? '99+' : unread.data!.total}</span>}</Link>
          <Link className="header-orders" to="/orders"><ShoppingBag size={18} /> Orders</Link>
          <Link className="cart-pill" to="/cart" aria-label={`Cart with ${cartCount} items`}><ShoppingBag size={18} /> Cart{cartCount ? ` (${cartCount})` : ''}</Link></>}
          <div className="account-menu-wrap">
            <button
              ref={desktopTrigger}
              className="avatar-button"
              type="button"
              aria-label="Open account menu"
              aria-expanded={openNavigation === 'desktop'}
              aria-controls={openNavigation === 'desktop' ? disclosureId : undefined}
              onClick={() => toggleNavigation('desktop')}
            >
              {session.data?.fullName.slice(0, 1).toUpperCase() ?? <UserRound size={17} />}
            </button>
            {openNavigation === 'desktop' && (
              <div id={disclosureId} className="account-menu">
                <div><strong>{session.data?.fullName}</strong><span>{session.data?.email}</span></div>
                {customer && <><Link to="/account" onClick={closeNavigation}><UserRound size={16} /> Account</Link>
                <Link to="/favorites" onClick={closeNavigation}><Heart size={16} /> Favorites</Link>
                <Link to="/addresses" onClick={closeNavigation}><MapPin size={16} /> Saved addresses</Link></>}
                <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending}>
                  <LogOut size={16} /> {logout.isPending ? 'Signing out…' : 'Sign out'}
                </button>
              </div>
            )}
          </div>
        </> : <div className="guest-actions"><Link to="/login" state={{ from: returnPath }}>Log in</Link><Link to="/register" state={{ from: returnPath }}>Create account</Link></div>}
        <button
          ref={mobileTrigger}
          className="icon-button mobile-menu"
          type="button"
          aria-label="Open account navigation"
          aria-expanded={openNavigation === 'mobile'}
          aria-controls={openNavigation === 'mobile' ? disclosureId : undefined}
          onClick={() => toggleNavigation('mobile')}
        >
          <Menu size={21} />
        </button>
      </nav>
      {openNavigation === 'mobile' && (
        <div id={disclosureId} className="mobile-account-menu">
          {authenticated ? (
            <>
              <div><strong>{session.data?.fullName}</strong><span>{session.data?.email}</span></div>
              {customer && <><Link to="/account" onClick={closeNavigation}><UserRound size={16} /> Account</Link>
              <Link to="/orders" onClick={closeNavigation}><ShoppingBag size={16} /> Orders</Link>
              <Link to="/favorites" onClick={closeNavigation}><Heart size={16} /> Favorites</Link>
              <Link to="/notifications" onClick={closeNavigation}>
                <Bell size={16} /> Notifications{unread.data?.total ? ` (${unread.data.total})` : ''}
              </Link>
              <Link to="/cart" onClick={closeNavigation}>
                <ShoppingBag size={16} /> Cart{cartCount ? ` (${cartCount})` : ''}
              </Link>
              <Link to="/addresses" onClick={closeNavigation}><MapPin size={16} /> Saved addresses</Link></>}
              <button type="button" onClick={() => logout.mutate()} disabled={logout.isPending}>
                <LogOut size={16} /> {logout.isPending ? 'Signing out…' : 'Sign out'}
              </button>
            </>
          ) : (
            <>
              <Link to="/login" state={{ from: returnPath }} onClick={closeNavigation}>Log in</Link>
              <Link to="/register" state={{ from: returnPath }} onClick={closeNavigation}>Create account</Link>
            </>
          )}
        </div>
      )}
    </div>
    {onSearch && <div className="shell mobile-search-wrap"><label className="header-search mobile-search"><Search size={18} aria-hidden="true" /><span className="sr-only">Search restaurants</span><input value={search} onChange={(event) => onSearch(event.target.value)} placeholder="Search restaurants or food" /></label></div>}
  </header>
}
