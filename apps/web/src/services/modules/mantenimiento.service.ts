import { api } from '../api/client'
import type { CrearMantenimientoRequest, MantenimientoResponse, NovedadPendiente } from '../../types/api'

/** Registro de intervenciones (numeral 4.3). El historial se consulta en la hoja de vida de cada embarcación. */
export const mantenimientoService = {
  registrar: (d: CrearMantenimientoRequest) => api.post<MantenimientoResponse>('/mantenimientos', d),
  obtener: (id: string) => api.get<MantenimientoResponse>(`/mantenimientos/${id}`),
  /** Novedades mecánicas abiertas de los viajes de la embarcación, para marcarlas como resueltas. */
  novedadesAbiertas: (embarcacionId: string) =>
    api.get<NovedadPendiente[]>(`/mantenimientos/novedades-abiertas?embarcacionId=${embarcacionId}`),
}
