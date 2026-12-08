import { Modal } from '../../components/ui/Modal'
import type { OperacionResponse } from '../../types/api'
import { EMBARCACION } from '../../types/enums'
import { RegistroUsuarios } from '../usuarios/RegistroUsuariosPage'

/**
 * Embarque desde la bitácora del viaje (solo taquillero): el mismo registro de taquilla, con el viaje ya
 * fijado. Se elige el embarcadero (origen o una parada intermedia); en una parada intermedia aparece
 * primero el paso de desembarque para liberar el cupo. Se cierra al registrar el abordaje.
 */
export function DialogoEmbarque({ op, abierto, onCerrar }: { op: OperacionResponse; abierto: boolean; onCerrar: () => void }) {
  if (!abierto) return null
  return (
    <Modal abierto onCerrar={onCerrar} ancho="lg" titulo="Registrar embarque"
      subtitulo={`Viaje ${op.codigo} · ${EMBARCACION[op.embarcacion.nombre]} · ${op.embarcaderoOrigen} → ${op.embarcaderoDestino}`}>
      <RegistroUsuarios viajeFijo={op} onRegistrado={onCerrar} />
    </Modal>
  )
}
