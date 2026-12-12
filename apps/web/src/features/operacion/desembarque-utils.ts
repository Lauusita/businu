import type { OperacionResponse } from '../../types/api'
import { embarcaderoDesdeDescripcion, type Embarcaderos } from '../../types/enums'

/** Paradas intermedias del recorrido: las únicas donde se registra desembarque (en el destino bajan todos). */
export const paradasIntermedias = (op: OperacionResponse) => (op.ocupacion ?? []).filter((t) => t.paradaIntermedia)

/** La embarcación ya llegó al embarcadero: el operador registró su parada (o es el origen). */
export const paradaRegistrada = (op: OperacionResponse, e: Embarcaderos) =>
  op.paradas.some((p) => embarcaderoDesdeDescripcion(p.embarcadero) === e)

/**
 * Embarcadero donde está la embarcación ahora: el último registrado del recorrido que no sea el destino
 * (el origen si aún no hay paradas). Es donde normalmente se embarca y desembarca en este momento.
 */
export function puntoActual(op: OperacionResponse): Embarcaderos | undefined {
  const tramos = (op.ocupacion ?? []).slice(0, -1)
  return tramos.filter((t) => paradaRegistrada(op, t.embarcadero)).at(-1)?.embarcadero ?? tramos[0]?.embarcadero
}

/** Mientras el viaje sigue en curso, se refresca solo: la taquilla ve al momento la parada que registra el operador. */
export const REFRESCO_EN_CURSO = 15_000
export const refrescoSiEnCurso = (op?: OperacionResponse) =>
  op?.estado === 'EN_CURSO' ? REFRESCO_EN_CURSO : op?.estado === 'PROGRAMADO' ? 2 * REFRESCO_EN_CURSO : false
