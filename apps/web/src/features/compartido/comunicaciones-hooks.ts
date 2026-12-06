import { useQuery } from '@tanstack/react-query'
import { usePermiso } from '../../hooks/usePermiso'
import { comunicacionesService } from '../../services/modules/comunicaciones.service'
import type { TipoReferenciaFalla } from '../../types/enums'

/** Las novedades de infraestructura las comunica cualquiera que pueda registrarlas; las demás, supervisor u operador. */
export function usePuedeComunicar(tipo: TipoReferenciaFalla) {
  const infra = usePermiso('infraestructura.comunicar')
  const otras = usePermiso('comunicaciones')
  return tipo === 'INFRAESTRUCTURA' ? infra : otras
}

export function useDestinatario() {
  return useQuery({
    queryKey: ['comunicaciones', 'destinatario'],
    queryFn: comunicacionesService.destinatario,
    staleTime: 10 * 60_000,
  })
}
