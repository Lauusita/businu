import { api } from '../api/client'
import type {
  ActualizarOperacionRequest, AnularOperacionRequest, CorregirZarpeRequest, CrearOperacionRequest, IniciarZarpeRequest, ProgramarViajeRequest, ReprogramarViajeRequest, DesembarqueRequest, FiltroOperaciones, FinalizarOperacionRequest,
  OperacionResponse, OperacionResumen, Pagina, ParadaRequest, ParametrosPagina, SuspenderOperacionRequest,
} from '../../types/api'
import type { Embarcaderos } from '../../types/enums'

/** Bitácoras de viaje (operaciones, numeral 4.1). */
export const viajesService = {
  listar: (filtro: FiltroOperaciones = {}, pagina: ParametrosPagina = {}) =>
    api.get<Pagina<OperacionResumen>>('/operaciones', { ...filtro, ...pagina }),
  abiertas: (embarcadero?: Embarcaderos) => api.get<OperacionResumen[]>('/operaciones/abiertas', { embarcadero }),
  obtener: (id: string) => api.get<OperacionResponse>(`/operaciones/${id}`),
  crear: (d: CrearOperacionRequest) => api.post<OperacionResponse>('/operaciones', d),
  /** Agenda un viaje (embarcación, recorrido y hora). */
  programar: (d: ProgramarViajeRequest) => api.post<OperacionResponse>('/operaciones/programados', d),
  reprogramar: (id: string, d: ReprogramarViajeRequest) => api.patch<OperacionResponse>(`/operaciones/${id}/programacion`, d),
  cancelarProgramacion: (id: string) => api.delete<void>(`/operaciones/${id}/programacion`),
  /** Llegó la hora del viaje programado: completa el zarpe y queda en curso. */
  iniciarZarpe: (id: string, d: IniciarZarpeRequest) => api.post<OperacionResponse>(`/operaciones/${id}/zarpe`, d),
  actualizar: (id: string, d: ActualizarOperacionRequest) => api.patch<OperacionResponse>(`/operaciones/${id}`, d),
  agregarTripulante: (id: string, personalId: string) =>
    api.post<OperacionResponse>(`/operaciones/${id}/tripulacion/${personalId}`),
  quitarTripulante: (id: string, personalId: string) =>
    api.delete<OperacionResponse>(`/operaciones/${id}/tripulacion/${personalId}`),
  registrarParada: (id: string, d: ParadaRequest) => api.post<OperacionResponse>(`/operaciones/${id}/paradas`, d),
  /** Corrige hora de zarpe, recorrido u horómetro inicial mal registrados. */
  corregirZarpe: (id: string, d: CorregirZarpeRequest) => api.post<OperacionResponse>(`/operaciones/${id}/correccion`, d),
  /** Anula un viaje en curso registrado por error (sin pasajeros): deshace el zarpe. */
  anular: (id: string, d: AnularOperacionRequest) => api.post<void>(`/operaciones/${id}/anulacion`, d),
  finalizar: (id: string, d: FinalizarOperacionRequest) => api.post<OperacionResponse>(`/operaciones/${id}/finalizar`, d),
  suspender: (id: string, d: SuspenderOperacionRequest) => api.post<OperacionResponse>(`/operaciones/${id}/suspender`, d),
  /** Pasajeros que bajan en una parada intermedia: libera cupo para los que suben ahí. */
  desembarcar: (id: string, d: DesembarqueRequest) => api.post<OperacionResponse>(`/operaciones/${id}/desembarques`, d),
  eliminarDesembarque: (id: string, desembarqueId: string) =>
    api.delete<OperacionResponse>(`/operaciones/${id}/desembarques/${desembarqueId}`),
}
