import { useEffect, type RefObject } from 'react'

export function useDialogFocus<T extends HTMLElement>(initialFocus: RefObject<T | null>) {
  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    initialFocus.current?.focus()
    return () => {
      if (opener?.isConnected) opener.focus()
    }
  }, [initialFocus])
}
