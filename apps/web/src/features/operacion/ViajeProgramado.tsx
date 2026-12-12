import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { CalendarClock, CalendarX2, Pencil, Ship, Timer } from 'lucide-react'
import { useNavigate } from 'react-router'
import { Pagina } from '../../app/layouts/Pagina'
import { ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Boton } from '../../components/ui/Boton'
import { Campo, Entrada, Selector } from '../../components/ui/Campo'
import { EstadoOperacionInsignia } from '../../components/ui/InsigniasEstado'
import { Modal } from '../../components/ui/Modal'
import { Dato, EncabezadoTarjeta, Tarjeta } from '../../components/ui/Tarjeta'
import { useEmbarcaciones } from '../../hooks/consultas'
import { useAhora } from '../../hooks/useAhora'
import { usePermiso } from '../../hooks/usePermiso'
import { viajesService } from '../../services/modules/viajes.service'
import type { OperacionResponse } from '../../types/api'
import { EMBARCACION, nombreEmbarcadero } from '../../types/enums'
import { aLocal, ahoraLocal, fechaHora, fechaLarga, instanteSiCambio, localAInstant } from '../../utils/formato'
import { Trazabilidad } from '../compartido/Trazabilidad'

/** "en 1 h 20 min" / "en 5 min" hasta la hora indicada. */
function faltan(hasta: number, ahora: number) {
  const min = Math.max(0, Math.ceil((hasta - ahora) / 60000))
  if (min < 60) return `${min} min`
  const dias = Math.floor(min / 1440)
  if (dias >= 1) return `${dias} día(s) ${Math.floor((min % 1440) / 60)} h`
  return `${Math.floor(min / 60)} h ${min % 60} min`
}

/**
 * Detalle de un viaje PROGRAMADO: solo tiene embarcación, recorrido y hora. Las opciones del viaje
 * (zarpe, pasajeros, novedades) se habilitan cuando llega la hora del zarpe.
 */
export function ViajeProgramado({ op }: { op: OperacionResponse }) {
  const puedeEditar = usePermiso('viajes.registrar')
  const navegar = useNavigate()
  const ahora = useAhora()
  const [dialogo, setDialogo] = useState<'reprogramar' | 'cancelar' | null>(null)
  const hora = new Date(op.fechaHoraInicio).getTime()
  const yaEsHora = ahora >= hora

  return (
    <Pagina
      titulo={`Viaje programado ${op.codigo}`}
      migas={[{ etiqueta: 'Operación' }, { etiqueta: 'Viajes', a: '/viajes' }, { etiqueta: op.codigo }]}
      descripcion={yaEsHora
        ? 'Llegó la hora del viaje: registre el zarpe para habilitar los pasajeros y las novedades.'
        : 'Los pasajeros y las novedades se registran cuando llegue la hora del zarpe.'}
      acciones={puedeEditar ? (
        <>
          <Boton variante="fantasma" icono={<CalendarX2 className="size-4" />} onClick={() => setDialogo('cancelar')}>Cancelar viaje</Boton>
          <Boton variante="secundario" icono={<Pencil className="size-4" />} onClick={() => setDialogo('reprogramar')}>Cambiar embarcación u hora</Boton>
          <Boton variante="embarque" icono={<Ship className="size-4" />} disabled={!yaEsHora} title={yaEsHora ? undefined : 'Disponible a la hora del zarpe'}
            onClick={() => navegar(`/viajes/${op.id}/zarpe`)}>Iniciar zarpe</Boton>
        </>
      ) : undefined}
    >
      <Tarjeta>
        <div className="flex flex-wrap items-center gap-2.5">
          <span className="font-titulo text-[24px] text-noche">{op.codigo}</span>
          <EstadoOperacionInsignia estado={op.estado} />
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <Dato etiqueta="Zarpe programado">{fechaLarga(op.fechaHoraInicio)} · {fechaHora(op.fechaHoraInicio).split(' · ')[1]}</Dato>
          <Dato etiqueta="Embarcación">{EMBARCACION[op.embarcacion.nombre]} · {op.embarcacion.patente}</Dato>
          <Dato etiqueta="Recorrido">{nombreEmbarcadero(op.embarcaderoOrigen)} → {nombreEmbarcadero(op.embarcaderoDestino)}</Dato>
          <Dato etiqueta="Programado por">{op.registradoPor ?? '—'}</Dato>
        </div>
        {yaEsHora ? (
          <Alerta tono="exito" titulo="Es la hora del zarpe">
            {puedeEditar
              ? 'Inicie el zarpe: registre la tripulación, la verificación previa y las condiciones. Después se habilitan los pasajeros, las paradas y las novedades.'
              : 'El operador debe registrar el zarpe. Después podrá registrar a los pasajeros.'}
          </Alerta>
        ) : (
          <Alerta tono="dorado" titulo={<span className="inline-flex items-center gap-1.5"><Timer className="size-4" aria-hidden />Zarpa en {faltan(hora, ahora)}</span>}>
            Las opciones del viaje (zarpe, pasajeros y novedades) se habilitan a la hora programada.
          </Alerta>
        )}
      </Tarjeta>

      <Tarjeta>
        <EncabezadoTarjeta titulo="Pendiente para el zarpe" icono={<CalendarClock />} />
        <ul className="m-0 pl-5 text-[13.5px] text-texto-2 flex flex-col gap-1">
          <li>Tripulación: 2 operadores de embarcación y al menos un guía.</li>
          <li>Verificación previa a la navegación y horómetros.</li>
          <li>Clima, nivel del río y condiciones mecánicas.</li>
          <li>Pasajeros (taquilla) y novedades, una vez la embarcación zarpe.</li>
        </ul>
      </Tarjeta>

      <Trazabilidad tipo="OPERACION" id={op.id} />

      {dialogo === 'reprogramar' && <DialogoReprogramar op={op} onCerrar={() => setDialogo(null)} />}
      {dialogo === 'cancelar' && <DialogoCancelar op={op} onCerrar={() => setDialogo(null)} />}
    </Pagina>
  )
}

function DialogoReprogramar({ op, onCerrar }: { op: OperacionResponse; onCerrar: () => void }) {
  const embarcaciones = useEmbarcaciones()
  const queryClient = useQueryClient()
  const { avisar } = useAvisos()
  const [embarcacionId, setEmbarcacionId] = useState(op.embarcacion.id)
  const [inicial] = useState(() => aLocal(op.fechaHoraInicio))
  const [hora, setHora] = useState(inicial)
  const [intentado, setIntentado] = useState(false)
  const error = !hora ? 'Indique la fecha y hora' : new Date(localAInstant(hora)) <= new Date() ? 'La hora debe ser posterior a la actual' : undefined
  const m = useMutation({
    mutationFn: () => viajesService.reprogramar(op.id, {
      embarcacionId: embarcacionId !== op.embarcacion.id ? embarcacionId : undefined,
      fechaHoraInicio: instanteSiCambio(hora, inicial) ?? undefined,
    }),
    onSuccess: (r) => {
      queryClient.setQueryData(['operacion', op.id], r)
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      avisar(`Viaje reprogramado: ${EMBARCACION[r.embarcacion.nombre]}, ${fechaHora(r.fechaHoraInicio)}.`)
      onCerrar()
    },
  })
  return (
    <Modal abierto onCerrar={onCerrar} titulo="Cambiar embarcación u hora" subtitulo={`Viaje ${op.codigo}`} ancho="sm"
      pie={<>
        <Boton variante="fantasma" onClick={onCerrar}>Cerrar</Boton>
        <Boton variante="institucional" cargando={m.isPending} onClick={() => { setIntentado(true); if (!error) m.mutate() }}>Guardar</Boton>
      </>}>
      <Campo etiqueta="Embarcación" obligatorio>
        {(p) => <Selector {...p} value={embarcacionId} onChange={(e) => setEmbarcacionId(e.target.value)}
          opciones={(embarcaciones.data ?? []).map((e) => ({ valor: e.id, etiqueta: EMBARCACION[e.nombre] }))} />}
      </Campo>
      <Campo etiqueta="Fecha y hora programada" obligatorio error={intentado ? error : undefined}>
        {(p) => <Entrada {...p} type="datetime-local" min={ahoraLocal()} value={hora} onChange={(e) => setHora(e.target.value)} />}
      </Campo>
      {m.error && <ErrorFormulario error={m.error} />}
    </Modal>
  )
}

function DialogoCancelar({ op, onCerrar }: { op: OperacionResponse; onCerrar: () => void }) {
  const queryClient = useQueryClient()
  const navegar = useNavigate()
  const { avisar } = useAvisos()
  const m = useMutation({
    mutationFn: () => viajesService.cancelarProgramacion(op.id),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['operacion', op.id] })
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      avisar(`Viaje programado ${op.codigo} cancelado.`)
      navegar('/viajes', { replace: true })
    },
  })
  return (
    <Modal abierto onCerrar={onCerrar} titulo="Cancelar viaje programado" ancho="sm"
      pie={<>
        <Boton variante="fantasma" onClick={onCerrar}>Volver</Boton>
        <Boton variante="peligro" cargando={m.isPending} onClick={() => m.mutate()}>Cancelar viaje</Boton>
      </>}>
      <p className="m-0 text-[14px]">
        Se eliminará el viaje <b>{op.codigo}</b> ({EMBARCACION[op.embarcacion.nombre]}, {fechaHora(op.fechaHoraInicio)}). Como aún no ha zarpado, no tiene pasajeros ni bitácora.
      </p>
      {m.error && <ErrorFormulario error={m.error} />}
    </Modal>
  )
}
