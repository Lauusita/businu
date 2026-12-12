import { useEffect, useState } from 'react'

/** Hora actual que se actualiza sola (para habilitar el zarpe justo cuando llega la hora). */
export function useAhora(cadaMs = 15_000) {
  const [ahora, setAhora] = useState(() => Date.now())
  useEffect(() => {
    const t = window.setInterval(() => setAhora(Date.now()), cadaMs)
    return () => window.clearInterval(t)
  }, [cadaMs])
  return ahora
}
