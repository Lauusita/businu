import { api } from '../api/client'
import type { ComunicacionRequest, ComunicacionResponse } from '../../types/api'
import type { TipoReferenciaFalla } from '../../types/enums'

/** Comunicación de fallas y novedades al supervisor del contrato por correo (§7.1.12, R50, §4.4). */
export const comunicacionesService = {
  registrar: (d: ComunicacionRequest) => api.post<ComunicacionResponse>('/comunicaciones', d),
  /** Correo del supervisor del contrato al que llegan las comunicaciones (null si no está configurado). */
  destinatario: () => api.get<{ destinatario: string } | undefined>('/comunicaciones/destinatario'),
  reintentar: (id: string) => api.post<ComunicacionResponse>(`/comunicaciones/${id}/reintentar`),
  /** Asunto y cuerpo que el servidor genera a partir del registro (lo que se enviará). */
  vistaPrevia: (referenciaTipo: TipoReferenciaFalla, referenciaId: string) =>
    api.get<{ asunto: string; mensaje: string }>('/comunicaciones/vista-previa', { referenciaTipo, referenciaId }),
  listar: (referenciaTipo: TipoReferenciaFalla, referenciaId: string) =>
    api.get<ComunicacionResponse[]>('/comunicaciones', { referenciaTipo, referenciaId }),
}
