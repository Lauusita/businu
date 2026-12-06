import type { OperacionResponse } from '../../types/api'

/** Paradas intermedias del recorrido: las únicas donde se registra desembarque (en el destino bajan todos). */
export const paradasIntermedias = (op: OperacionResponse) => (op.ocupacion ?? []).filter((t) => t.paradaIntermedia)
