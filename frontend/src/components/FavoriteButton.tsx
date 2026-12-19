import { useEffect, useId } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Heart } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '../api/client'
import { safeErrorMessage } from '../api/errors'
import { favoriteApi } from '../api/favorites'
import { queryKeys } from '../api/queryKeys'
import { useCurrentUser } from '../hooks/useCustomer'

type Props = {
  restaurantId: string
  restaurantName: string
  membershipScope?: string[]
  className?: string
  demo?: boolean
}

export function FavoriteButton({
  restaurantId, restaurantName, membershipScope = [restaurantId], className = 'favorite-button', demo = false,
}: Props) {
  const session = useCurrentUser()
  const client = useQueryClient()
  const navigate = useNavigate()
  const location = useLocation()
  const errorId = useId()
  const authenticated = Boolean(session.data)
  const canSave = session.data?.roles.includes('CUSTOMER') ?? false
  const returnPath = `${location.pathname}${location.search}`
  const key = queryKeys.favoriteMembership(membershipScope)
  const membership = useQuery({
    queryKey: key,
    queryFn: () => favoriteApi.membership(membershipScope),
    enabled: canSave && !demo,
    staleTime: 30_000,
    retry: false,
  })
  const saved = membership.data?.savedRestaurantIds.includes(restaurantId) ?? false

  useEffect(() => {
    if (membership.error instanceof ApiError && membership.error.status === 401) {
      client.setQueryData(queryKeys.currentUser, null)
      client.removeQueries({ queryKey: ['customer'] })
    }
  }, [client, membership.error])

  const mutation = useMutation({
    mutationFn: (remove: boolean) => remove ? favoriteApi.remove(restaurantId) : favoriteApi.add(restaurantId),
    onSuccess: (_, removed) => {
      client.setQueryData(key, (current: { savedRestaurantIds: string[] } | undefined) => {
        if (!current) return current
        const savedIds = new Set(current.savedRestaurantIds)
        if (removed) savedIds.delete(restaurantId)
        else savedIds.add(restaurantId)
        return { savedRestaurantIds: Array.from(savedIds) }
      })
      void client.invalidateQueries({ queryKey: queryKeys.favorites })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 401) {
        client.setQueryData(queryKeys.currentUser, null)
        client.removeQueries({ queryKey: ['customer'] })
        navigate('/login', { state: { from: returnPath } })
      }
    },
  })

  function click() {
    if (demo) return
    if (!authenticated) {
      navigate('/login', { state: { from: returnPath } })
      return
    }
    if (membership.isError) {
      void membership.refetch()
      return
    }
    if (membership.isSuccess) mutation.mutate(saved)
  }

  const unavailable = demo || (authenticated && !canSave)
  const label = unavailable ? `${restaurantName} cannot be saved in this view`
    : membership.isError ? `Retry favorite status for ${restaurantName}`
      : saved ? `Remove ${restaurantName} from favorites` : `Save ${restaurantName} to favorites`
  const failure = mutation.error
    ? safeErrorMessage(mutation.error, 'Could not change this favorite. Try again.')
    : membership.isError ? 'Favorite status could not be loaded.' : null

  return (
    <>
      <button
        type="button"
        className={`${className}${saved ? ' is-favorite' : ''}`}
        aria-label={label}
        aria-pressed={canSave && !membership.isSuccess ? undefined : saved}
        aria-describedby={failure ? errorId : undefined}
        title={label}
        disabled={unavailable || mutation.isPending || (canSave && membership.isFetching)}
        onClick={click}
      >
        <Heart size={18} fill={saved ? 'currentColor' : 'none'} />
      </button>
      {failure && <span id={errorId} className="favorite-feedback" role="alert">{failure}</span>}
    </>
  )
}
