import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Boton } from '../../components/ui/Boton'
import { AreaTexto, Campo, Entrada, Selector } from '../../components/ui/Campo'
import { Modal } from '../../components/ui/Modal'
import { useAhora } from '../../hooks/useAhora'
import { viajesService } from '../../services/modules/viajes.service'
import type { CorregirZarpeRequest, OperacionResponse } from '../../types/api'
import { EMBARCACION, EMBARCADERO, TERMINALES, type Embarcaderos, nombreMotor } from '../../types/enums'
import { aLocal, decimal, fechaHora, localAInstant } from '../../utils/formato'

type Props = { op: OperacionResponse; onCerrar: () => void }

/** La respuesta trae el embarcadero como descripción («Rancho Grande»); se pasa al código del enum. */
const codigoEmbarcadero = (v: string) =>
  (Object.entries(EMBARCADERO).find(([codigo, desc]) => codigo === v || desc === v)?.[0] ?? v) as Embarcaderos

const tienePasajeros = (op: OperacionResponse) => op.totalUsuariosTransportados > 0 || (op.desembarques?.length ?? 0) > 0

/**
 * Corrige datos del zarpe mal registrados mientras el viaje está en curso: hora de zarpe, recorrido
 * (si aún no hay pasajeros ni paradas) y horómetro inicial de cada motor. El motivo queda en las observaciones.
 */
export function DialogoCorregirZarpe({ op, onCerrar, onAnular }: Props & { onAnular: () => void }) {
  const queryClient = useQueryClient()
  const { avisar } = useAvisos()
  const ahora = useAhora()
  const origenActual = codigoEmbarcadero(op.embarcaderoOrigen)
  const destinoActual = codigoEmbarcadero(op.embarcaderoDestino)
  const [inicialHora] = useState(() => aLocal(op.fechaHoraInicio))
  const [horaZarpe, setHoraZarpe] = useState(inicialHora)
  const [origen, setOrigen] = useState<Embarcaderos>(origenActual)
  const destino = TERMINALES.find((t) => t !== origen) ?? destinoActual
  const horometros = op.horometros ?? []
  const [lecturas, setLecturas] = useState<Record<string, string>>(() =>
    Object.fromEntries(horometros.map((h) => [h.motorId, h.lecturaInicial !== undefined ? String(h.lecturaInicial) : ''])))
  const [motivo, setMotivo] = useState('')
  const [intentado, setIntentado] = useState(false)

  // El recorrido solo se corrige antes de registrar pasajeros, desembarques o paradas intermedias
  const recorridoBloqueado = tienePasajeros(op) || op.paradas.length > 1
  const cambiaHora = horaZarpe !== inicialHora
  const cambiaRecorrido = origen !== origenActual
  const lecturasCambiadas = horometros
    .filter((h) => lecturas[h.motorId] !== '' && Number(lecturas[h.motorId]) !== h.lecturaInicial)
    .map((h) => ({ motorId: h.motorId, lectura: Number(lecturas[h.motorId]) }))

  const errores: Record<string, string> = {}
  if (!horaZarpe) errores.hora = 'Indique la hora de zarpe'
  else if (new Date(localAInstant(horaZarpe)).getTime() > ahora) errores.hora = 'No puede ser posterior a la hora actual'
  horometros.forEach((h) => {
    const v = lecturas[h.motorId]
    if (v === '' || v === undefined) errores[h.motorId] = 'Registre la lectura'
    else if (Number(v) < 0) errores[h.motorId] = 'No puede ser negativa'
  })
  if (!motivo.trim()) errores.motivo = 'Indique por qué se corrige'
  const sinCambios = !cambiaHora && !cambiaRecorrido && lecturasCambiadas.length === 0

  const m = useMutation({
    mutationFn: () => {
      const d: CorregirZarpeRequest = { motivo: motivo.trim() }
      if (cambiaHora) d.fechaHoraInicio = localAInstant(horaZarpe)
      if (cambiaRecorrido) { d.embarcaderoOrigen = origen; d.embarcaderoDestino = destino }
      if (lecturasCambiadas.length) d.lecturasHorometro = lecturasCambiadas
      return viajesService.corregirZarpe(op.id, d)
    },
    onSuccess: (r) => {
      queryClient.setQueryData(['operacion', op.id], r)
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      queryClient.invalidateQueries({ queryKey: ['motores'] })
      queryClient.invalidateQueries({ queryKey: ['embarcaciones'] })
      avisar('Zarpe corregido. El cambio quedó anotado en las observaciones.')
      onCerrar()
    },
  })
  const enviar = () => {
    setIntentado(true)
    if (Object.keys(errores).length || sinCambios) return
    m.mutate()
  }

  return (
    <Modal abierto onCerrar={onCerrar} titulo="Corregir zarpe" ancho="lg"
      subtitulo="Corrija la hora, el recorrido o el horómetro inicial si se registraron mal. El cambio y el motivo quedan en la bitácora."
      pie={<><Boton variante="fantasma" onClick={onCerrar}>Cancelar</Boton><Boton variante="institucional" cargando={m.isPending} onClick={enviar}>Guardar corrección</Boton></>}>
      <Campo etiqueta="Hora de zarpe" obligatorio error={intentado ? errores.hora : undefined}>
        {(p) => <Entrada {...p} type="datetime-local" value={horaZarpe} onChange={(e) => setHoraZarpe(e.target.value)} />}
      </Campo>
      <Campo etiqueta="Recorrido"
        ayuda={recorridoBloqueado ? 'Ya hay pasajeros o paradas registrados: el recorrido no se puede cambiar. Si está mal, suspenda el viaje y registre uno nuevo.' : undefined}>
        {(p) => (
          <Selector {...p} value={origen} disabled={recorridoBloqueado} onChange={(e) => setOrigen(e.target.value as Embarcaderos)}
            opciones={TERMINALES.map((o) => ({ valor: o, etiqueta: `${EMBARCADERO[o]} → ${EMBARCADERO[TERMINALES.find((t) => t !== o) ?? o]}` }))} />
        )}
      </Campo>
      {horometros.length > 0 && (
        <div className="grid gap-3 sm:grid-cols-2">
          {horometros.map((h) => (
            <Campo key={h.motorId} etiqueta={`Horómetro inicial · ${nombreMotor(h)}`} obligatorio
              ayuda={`Registrado: ${decimal(h.lecturaInicial)} h`} error={intentado ? errores[h.motorId] : undefined}>
              {(p) => <Entrada {...p} type="number" min={0} step="0.1" inputMode="decimal" sufijo="h" value={lecturas[h.motorId] ?? ''}
                onChange={(e) => setLecturas((l) => ({ ...l, [h.motorId]: e.target.value }))} />}
            </Campo>
          ))}
        </div>
      )}
      <Campo etiqueta="Motivo de la corrección" obligatorio error={intentado ? errores.motivo : undefined}>
        {(p) => <AreaTexto {...p} maxLength={500} placeholder="Ej.: se digitó mal el horómetro del motor babor" value={motivo} onChange={(e) => setMotivo(e.target.value)} />}
      </Campo>
      {intentado && sinCambios && <Alerta tono="aviso">No hay cambios: modifique la hora, el recorrido o algún horómetro.</Alerta>}
      <ErrorFormulario error={m.error} />
      {!tienePasajeros(op) && (
        <div className="flex flex-col gap-2 border-t border-borde pt-3">
          <p className="m-0 text-[13px] text-texto-2">¿El viaje no debía registrarse (embarcación equivocada, viaje duplicado)? Anúlelo y regístrelo de nuevo.</p>
          <div><Boton variante="peligro" pequeno onClick={onAnular}>Anular viaje</Boton></div>
        </div>
      )}
    </Modal>
  )
}

/**
 * Anula un viaje en curso registrado por error y sin pasajeros: se elimina la bitácora, el horómetro de los
 * motores vuelve al valor anterior al zarpe y la tripulación queda disponible.
 */
export function DialogoAnularViaje({ op, onCerrar }: Props) {
  const queryClient = useQueryClient()
  const navegar = useNavigate()
  const { avisar } = useAvisos()
  const [motivo, setMotivo] = useState('')
  const [intentado, setIntentado] = useState(false)
  const m = useMutation({
    mutationFn: () => viajesService.anular(op.id, { motivo: motivo.trim() }),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ['operacion', op.id] })
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      queryClient.invalidateQueries({ queryKey: ['personal'] })
      queryClient.invalidateQueries({ queryKey: ['motores'] })
      queryClient.invalidateQueries({ queryKey: ['embarcaciones'] })
      avisar(`Viaje ${op.codigo} anulado. Ya puede registrar el zarpe correcto.`)
      navegar('/viajes', { replace: true })
    },
  })
  return (
    <Modal abierto onCerrar={onCerrar} titulo="Anular viaje" ancho="sm"
      pie={<>
        <Boton variante="fantasma" onClick={onCerrar}>Volver</Boton>
        <Boton variante="peligro" cargando={m.isPending} onClick={() => { setIntentado(true); if (motivo.trim()) m.mutate() }}>Anular viaje</Boton>
      </>}>
      <p className="m-0 text-[14px]">
        Se eliminará el viaje <b>{op.codigo}</b> ({EMBARCACION[op.embarcacion.nombre]}, {fechaHora(op.fechaHoraInicio)}) como si no se hubiera registrado:
      </p>
      <ul className="m-0 flex flex-col gap-1 pl-5 text-[13.5px]">
        <li>El horómetro de los motores vuelve al valor que tenía antes del zarpe.</li>
        <li>La tripulación queda disponible para otro viaje.</li>
        <li>Los cargues de combustible pasan al siguiente viaje.</li>
      </ul>
      <Campo etiqueta="Motivo de la anulación" obligatorio error={intentado && !motivo.trim() ? 'Indique por qué se anula' : undefined}>
        {(p) => <AreaTexto {...p} maxLength={500} placeholder="Ej.: se registró con el horómetro equivocado" value={motivo} onChange={(e) => setMotivo(e.target.value)} />}
      </Campo>
      <ErrorFormulario error={m.error} />
    </Modal>
  )
}
