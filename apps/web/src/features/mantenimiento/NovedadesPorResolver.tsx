import { useQuery } from '@tanstack/react-query'
import { Casilla } from '../../components/ui/Campo'
import { Boton } from '../../components/ui/Boton'
import { Cargando, ErrorCarga } from '../../components/feedback/Estados'
import { Insignia } from '../../components/ui/Insignia'
import { SeveridadInsignia } from '../../components/ui/InsigniasEstado'
import { mantenimientoService } from '../../services/modules/mantenimiento.service'
import type { NovedadPendiente } from '../../types/api'
import { SISTEMA_INTERVENIDO, type SistemaIntervenido } from '../../types/enums'
import { fechaHora } from '../../utils/formato'

const useNovedadesAbiertas = (embarcacionId?: string) =>
  useQuery({
    queryKey: ['novedades-abiertas', embarcacionId],
    queryFn: () => mantenimientoService.novedadesAbiertas(embarcacionId!),
    enabled: !!embarcacionId,
  })

/**
 * Novedades mecánicas abiertas reportadas en los viajes de la embarcación. Las marcadas quedan
 * resueltas por este mantenimiento (con la fecha de la intervención). Las del sistema intervenido se
 * muestran primero; las reportadas después de la fecha de la intervención no se pueden marcar.
 */
export function NovedadesPorResolver({ embarcacionId, sistema, fechaIntervencion, valor, onCambio }: {
  embarcacionId?: string
  sistema: SistemaIntervenido | ''
  /** Instante ISO de la intervención. */
  fechaIntervencion?: string
  valor: string[]
  onCambio: (ids: string[]) => void
}) {
  const q = useNovedadesAbiertas(embarcacionId)
  if (!embarcacionId) return null
  if (q.isLoading) return <Cargando alto={60} />
  if (q.error) return <ErrorCarga error={q.error} onReintentar={() => q.refetch()} />
  const lista = [...(q.data ?? [])].sort((a, b) => Number(b.sistema === sistema) - Number(a.sistema === sistema))
  if (!lista.length) return <p className="m-0 text-[13px] text-texto-2">La embarcación no tiene novedades mecánicas abiertas en sus viajes.</p>

  const posterior = (n: NovedadPendiente) => !!fechaIntervencion && new Date(n.fechaViaje) > new Date(fechaIntervencion)
  const delSistema = lista.filter((n) => n.sistema === sistema && !posterior(n))
  const alternar = (id: string, marcar: boolean) => onCambio(marcar ? [...valor, id] : valor.filter((x) => x !== id))

  return (
    <div className="flex flex-col gap-2.5">
      {sistema && delSistema.length > 0 && delSistema.some((n) => !valor.includes(n.id)) && (
        <div>
          <Boton variante="suave" pequeno onClick={() => onCambio([...new Set([...valor, ...delSistema.map((n) => n.id)])])}>
            Marcar las de {SISTEMA_INTERVENIDO[sistema].toLowerCase()} ({delSistema.length})
          </Boton>
        </div>
      )}
      {lista.map((n) => (
        <div key={n.id} className="p-3 rounded-[12px] bg-fondo">
          <Casilla
            checked={valor.includes(n.id)}
            disabled={posterior(n)}
            onChange={(e) => alternar(n.id, e.target.checked)}
            etiqueta={
              <span className="inline-flex flex-wrap items-center gap-1.5">
                <b>{n.condicionDescripcion}</b>
                <SeveridadInsignia severidad={n.severidad} />
                {sistema && n.sistema === sistema && <Insignia tono="info">Coincide con el sistema intervenido</Insignia>}
              </span>
            }
            descripcion={
              <>
                Viaje {n.codigoViaje} · {fechaHora(n.fechaViaje)}
                {n.detalle && n.detalle !== 'Sin detalle' && ` · ${n.detalle}`}
                {posterior(n) && ' · reportada después de la fecha de la intervención'}
              </>
            }
          />
        </div>
      ))}
    </div>
  )
}
