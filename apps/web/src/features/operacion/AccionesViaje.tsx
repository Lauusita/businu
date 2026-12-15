import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Boton } from '../../components/ui/Boton'
import { AreaTexto, Campo, Casilla, Entrada, Selector } from '../../components/ui/Campo'
import { Chips } from '../../components/ui/Selecciones'
import { Modal } from '../../components/ui/Modal'
import { useMotores } from '../../hooks/consultas'
import { viajesService } from '../../services/modules/viajes.service'
import type { OperacionResponse } from '../../types/api'
import { CAUSA_SUSPENSION, CONDICION_CLIMATICA, EMBARCADERO, NIVEL_RIO, condicionDesdeDescripcion, opciones, type CausaSuspension, type CondicionClimatica, type Embarcaderos, type NivelRio, nombreMotor } from '../../types/enums'
import { ahoraLocal, decimal, instanteSiCambio, localAInstant, textoReal } from '../../utils/formato'
import { NovedadesMecanicas } from './NovedadesMecanicas'
import { aDTO, validarNovedades, type NovedadEditable } from './novedades'
import { paradaRegistrada, paradasIntermedias } from './desembarque-utils'

type Props = { op: OperacionResponse; abierto: boolean; onCerrar: () => void }

function useActualizarViaje(op: OperacionResponse, onCerrar: () => void, mensaje: string) {
  const queryClient = useQueryClient()
  const { avisar } = useAvisos()
  return (r: OperacionResponse) => {
    queryClient.setQueryData(['operacion', op.id], r)
    queryClient.invalidateQueries({ queryKey: ['operaciones'] })
    queryClient.invalidateQueries({ queryKey: ['personal'] })
    queryClient.invalidateQueries({ queryKey: ['motores'] })
    avisar(mensaje)
    onCerrar()
  }
}

/** Lecturas del horómetro de cada motor: obligatorias al finalizar y al suspender (R37). */
function useLecturas(op: OperacionResponse) {
  const motores = useMotores(op.embarcacion.id)
  const [lecturas, setLecturas] = useState<Record<string, string>>({})
  const minimo = (motorId: string) => {
    const h = op.horometros?.find((x) => x.motorId === motorId)
    return h?.lecturaInicial ?? motores.data?.find((m) => m.id === motorId)?.horometroActual ?? 0
  }
  const errores = Object.fromEntries(
    (motores.data ?? []).flatMap((m) => {
      const v = lecturas[m.id]
      if (v === undefined || v === '') return [[m.id, 'Registre la lectura']]
      if (Number(v) < minimo(m.id)) return [[m.id, `No puede ser menor que ${decimal(minimo(m.id))} h`]]
      return []
    }),
  )
  const campos = (intentado: boolean) =>
    motores.data?.map((m) => (
      <Campo key={m.id} etiqueta={`Horómetro · ${nombreMotor(m.banda)}`} obligatorio ayuda={`Al zarpar: ${decimal(minimo(m.id))} h`} error={intentado ? errores[m.id] : undefined}>
        {(p) => <Entrada {...p} type="number" min={0} step="0.1" inputMode="decimal" sufijo="h" value={lecturas[m.id] ?? ''} onChange={(e) => setLecturas((l) => ({ ...l, [m.id]: e.target.value }))} />}
      </Campo>
    ))
  return { cargando: motores.isLoading, errores, campos, valores: () => (motores.data ?? []).map((m) => ({ motorId: m.id, lectura: Number(lecturas[m.id]) })) }
}

export function DialogoFinalizar({ op, abierto, onCerrar }: Props) {
  const [fin, setFin] = useState(ahoraLocal())
  const [intentado, setIntentado] = useState(false)
  // Sin pasajeros registrados solo se finaliza confirmando que el viaje salió con la tripulación
  const sinRegistros = op.totalUsuariosTransportados === 0
  const [sinPasajeros, setSinPasajeros] = useState(false)
  const lect = useLecturas(op)
  const listo = useActualizarViaje(op, onCerrar, 'Viaje finalizado.')
  const m = useMutation({
    mutationFn: () => viajesService.finalizar(op.id, {
      fechaHoraFin: localAInstant(fin), lecturasHorometro: lect.valores(), sinPasajeros: sinRegistros && sinPasajeros,
    }),
    onSuccess: listo,
  })
  const errorFin = !fin ? 'Indique la hora de llegada' : undefined
  const falta = sinRegistros && !sinPasajeros
  const enviar = () => {
    setIntentado(true)
    if (errorFin || falta || Object.keys(lect.errores).length) return
    m.mutate()
  }
  return (
    <Modal abierto={abierto} onCerrar={onCerrar} titulo="Finalizar viaje" subtitulo="Registre la llegada al destino y el horómetro de cada motor."
      pie={<><Boton variante="fantasma" onClick={onCerrar}>Cancelar</Boton><Boton variante="institucional" cargando={m.isPending} onClick={enviar}>Finalizar viaje</Boton></>}>
      {sinRegistros && (
        <div className="flex flex-col gap-2.5 rounded-[12px] bg-advertencia-suave px-3.5 py-3">
          <p className="m-0 text-[13px]">Este viaje no tiene usuarios registrados. Si salió solo con la tripulación, confírmelo para poder finalizarlo.</p>
          <Casilla checked={sinPasajeros} onChange={(e) => setSinPasajeros(e.target.checked)}
            etiqueta={<b>El viaje salió sin pasajeros</b>}
            descripcion="No llegaron pasajeros y la embarcación zarpó solo con la tripulación para no retrasar la rotación." />
          {intentado && falta && <p role="alert" className="m-0 text-[12.5px] text-error">Confirme que el viaje salió sin pasajeros o registre los usuarios.</p>}
        </div>
      )}
      <Campo etiqueta="Hora de llegada" obligatorio error={intentado ? errorFin : undefined}>
        {(p) => <Entrada {...p} type="datetime-local" value={fin} onChange={(e) => setFin(e.target.value)} />}
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">{lect.campos(intentado)}</div>
      <ErrorFormulario error={m.error} />
    </Modal>
  )
}

export function DialogoSuspender({ op, abierto, onCerrar }: Props) {
  const [causa, setCausa] = useState<CausaSuspension | ''>('')
  const [detalle, setDetalle] = useState('')
  const [autoridad, setAutoridad] = useState('')
  const [inicialMomento] = useState(ahoraLocal)
  const [momento, setMomento] = useState(inicialMomento)
  const [intentado, setIntentado] = useState(false)
  const lect = useLecturas(op)
  const listo = useActualizarViaje(op, onCerrar, 'Viaje suspendido.')
  const m = useMutation({
    mutationFn: () => viajesService.suspender(op.id, {
      causa: causa as CausaSuspension, detalle: detalle.trim() || null, autoridad: autoridad.trim() || null,
      momento: instanteSiCambio(momento, inicialMomento), lecturasHorometro: lect.valores(),
    }),
    onSuccess: listo,
  })
  const errores: Record<string, string> = {}
  if (!causa) errores.causa = 'Seleccione la causa'
  if (causa === 'OTRA' && !detalle.trim()) errores.detalle = 'Describa la circunstancia'
  if (causa === 'INSTRUCCION_AUTORIDAD' && !autoridad.trim()) errores.autoridad = 'Indique la autoridad que dio la instrucción'
  const enviar = () => {
    setIntentado(true)
    if (Object.keys(errores).length || Object.keys(lect.errores).length) return
    m.mutate()
  }
  return (
    <Modal abierto={abierto} onCerrar={onCerrar} titulo="Suspender viaje" subtitulo="§7.1.7: la suspensión del viaje es definitiva y no bloquea la embarcación." ancho="lg"
      pie={<><Boton variante="fantasma" onClick={onCerrar}>Cancelar</Boton><Boton variante="peligro" cargando={m.isPending} onClick={enviar}>Suspender viaje</Boton></>}>
      <Campo etiqueta="Causa" obligatorio error={intentado ? errores.causa : undefined}>
        {(p) => <Selector {...p} vacio="Seleccione…" opciones={opciones(CAUSA_SUSPENSION)} value={causa} onChange={(e) => setCausa(e.target.value as CausaSuspension)} />}
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">
        <Campo etiqueta="Autoridad" obligatorio={causa === 'INSTRUCCION_AUTORIDAD'} opcional={causa !== 'INSTRUCCION_AUTORIDAD'} error={intentado ? errores.autoridad : undefined}>
          {(p) => <Entrada {...p} maxLength={150} value={autoridad} onChange={(e) => setAutoridad(e.target.value)} />}
        </Campo>
        <Campo etiqueta="Momento de la suspensión">
          {(p) => <Entrada {...p} type="datetime-local" value={momento} onChange={(e) => setMomento(e.target.value)} />}
        </Campo>
      </div>
      <Campo etiqueta="Detalle" obligatorio={causa === 'OTRA'} opcional={causa !== 'OTRA'} error={intentado ? errores.detalle : undefined}>
        {(p) => <AreaTexto {...p} maxLength={1000} value={detalle} onChange={(e) => setDetalle(e.target.value)} />}
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">{lect.campos(intentado)}</div>
      <ErrorFormulario error={m.error} />
    </Modal>
  )
}

export function DialogoParada({ op, abierto, onCerrar }: Props) {
  // Solo las paradas intermedias del recorrido que aún no tienen llegada (origen y destino no son paradas)
  const disponibles = paradasIntermedias(op).map((t) => t.embarcadero).filter((e) => !paradaRegistrada(op, e))
  const [elegido, setEmbarcadero] = useState<Embarcaderos | ''>('')
  const embarcadero = elegido || (disponibles.length === 1 ? disponibles[0] : '')
  const [llegada, setLlegada] = useState(ahoraLocal())
  const [salida, setSalida] = useState(ahoraLocal())
  const [intentado, setIntentado] = useState(false)
  const listo = useActualizarViaje(op, onCerrar, 'Parada registrada.')
  const m = useMutation({
    mutationFn: () => viajesService.registrarParada(op.id, { embarcadero: embarcadero as Embarcaderos, horaLlegada: localAInstant(llegada), horaSalida: localAInstant(salida) }),
    onSuccess: listo,
  })
  const errores: Record<string, string> = {}
  if (!embarcadero) errores.embarcadero = 'Seleccione el embarcadero'
  if (llegada && salida && salida < llegada) errores.salida = 'La salida debe ser posterior a la llegada'
  return (
    <Modal abierto={abierto} onCerrar={onCerrar} titulo="Registrar parada" subtitulo="Hora de ingreso y salida en un embarcadero intermedio. Con la llegada registrada, la taquilla puede desembarcar."
      pie={<><Boton variante="fantasma" onClick={onCerrar}>Cancelar</Boton><Boton variante="institucional" cargando={m.isPending} onClick={() => { setIntentado(true); if (!Object.keys(errores).length) m.mutate() }}>Registrar parada</Boton></>}>
      {!disponibles.length && <Alerta tono="info">No hay paradas intermedias pendientes en este recorrido.</Alerta>}
      <Campo etiqueta="Embarcadero" obligatorio error={intentado ? errores.embarcadero : undefined}>
        {(p) => <Selector {...p} vacio="Seleccione…" opciones={disponibles.map((e) => ({ valor: e, etiqueta: EMBARCADERO[e] }))} value={embarcadero} onChange={(e) => setEmbarcadero(e.target.value as Embarcaderos)} />}
      </Campo>
      <div className="grid gap-3 sm:grid-cols-2">
        <Campo etiqueta="Hora de ingreso" obligatorio>{(p) => <Entrada {...p} type="datetime-local" value={llegada} onChange={(e) => setLlegada(e.target.value)} />}</Campo>
        <Campo etiqueta="Hora de salida" obligatorio error={intentado ? errores.salida : undefined}>{(p) => <Entrada {...p} type="datetime-local" value={salida} onChange={(e) => setSalida(e.target.value)} />}</Campo>
      </div>
      <ErrorFormulario error={m.error} />
    </Modal>
  )
}

/** PATCH /operaciones/{id}: clima, nivel del río, condiciones mecánicas, novedades y observaciones. */
export function DialogoActualizar({ op, abierto, onCerrar }: Props) {
  const [clima, setClima] = useState<CondicionClimatica>(op.condicionClimatica ?? 'DESPEJADO')
  const [nivel, setNivel] = useState<NivelRio>(op.nivelRio ?? 'NORMAL')
  const [novedades, setNovedades] = useState<NovedadEditable[]>(() =>
    op.condicionesMecanicas.map((n) => ({ condicion: condicionDesdeDescripcion(n.condicion) ?? 'OTRA', severidad: n.severidad, detalle: n.detalle ?? '' })),
  )
  const [texto, setTexto] = useState(textoReal(op.novedades) ?? '')
  const [observaciones, setObservaciones] = useState(textoReal(op.observaciones) ?? '')
  const [intentado, setIntentado] = useState(false)
  const errNov = validarNovedades(novedades)
  const listo = useActualizarViaje(op, onCerrar, 'Bitácora actualizada.')
  const m = useMutation({
    mutationFn: () => viajesService.actualizar(op.id, {
      condicionClimatica: clima, nivelRio: nivel, condicionesMecanicas: aDTO(novedades), novedades: texto, observaciones,
    }),
    onSuccess: listo,
  })
  return (
    <Modal abierto={abierto} onCerrar={onCerrar} titulo="Actualizar condiciones y novedades" ancho="lg"
      pie={<><Boton variante="fantasma" onClick={onCerrar}>Cancelar</Boton><Boton variante="institucional" cargando={m.isPending} onClick={() => { setIntentado(true); if (!Object.keys(errNov).length) m.mutate() }}>Guardar cambios</Boton></>}>
      <div className="flex flex-col gap-2">
        <span className="etiqueta">Condición climática</span>
        <Chips etiqueta="Condición climática" opciones={opciones(CONDICION_CLIMATICA)} valor={clima} onCambio={setClima} />
      </div>
      <Campo etiqueta="Nivel del río">{(p) => <Selector {...p} opciones={opciones(NIVEL_RIO)} value={nivel} onChange={(e) => setNivel(e.target.value as NivelRio)} />}</Campo>
      <div className="flex flex-col gap-2">
        <span className="etiqueta">Condiciones mecánicas</span>
        <NovedadesMecanicas valor={novedades} onCambio={setNovedades} errores={intentado ? errNov : undefined} />
      </div>
      <Campo etiqueta="Novedades del recorrido" ayuda="Operacionales, climáticas o de seguridad">
        {(p) => <AreaTexto {...p} maxLength={2000} value={texto} onChange={(e) => setTexto(e.target.value)} />}
      </Campo>
      <Campo etiqueta="Observaciones" opcional>{(p) => <AreaTexto {...p} maxLength={2000} value={observaciones} onChange={(e) => setObservaciones(e.target.value)} />}</Campo>
      <ErrorFormulario error={m.error} />
    </Modal>
  )
}
