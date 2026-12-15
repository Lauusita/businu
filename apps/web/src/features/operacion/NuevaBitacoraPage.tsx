import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState, type ReactNode } from 'react'
import { CalendarClock, Check, CircleCheck, Info } from 'lucide-react'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { Pagina } from '../../app/layouts/Pagina'
import { useAuth } from '../../app/providers/auth-context'
import { Cargando, ErrorCarga, ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Avatar } from '../../components/ui/Avatar'
import { Boton } from '../../components/ui/Boton'
import { AreaTexto, Campo, Casilla, Entrada, Selector } from '../../components/ui/Campo'
import { cn } from '../../components/ui/cn'
import { Insignia } from '../../components/ui/Insignia'
import { Chips, Segmentado } from '../../components/ui/Selecciones'
import { PasoTarjeta, Tarjeta } from '../../components/ui/Tarjeta'
import { useEmbarcaciones, useMotores, useTripulacionDisponible } from '../../hooks/consultas'
import { useAhora } from '../../hooks/useAhora'
import { viajesService } from '../../services/modules/viajes.service'
import type { CrearOperacionRequest, OperacionResponse, VerificacionPrevia } from '../../types/api'
import { CONDICION_CLIMATICA, EMBARCACION, EMBARCADERO, ESTADO_EMBARCACION, ESTADO_NAVE, MALAS_CONDICIONES, NIVEL_RIO, ROL, TERMINALES, opciones, type CondicionClimatica, type Embarcaderos, type EstadoNave, type NivelRio, nombreMotor } from '../../types/enums'
import { ahoraLocal, decimal, fechaHora, instanteSiCambio, localAInstant } from '../../utils/formato'
import { NovedadesMecanicas } from './NovedadesMecanicas'
import { aDTO, validarNovedades, type NovedadEditable } from './novedades'

/** Los siete puntos de VerificacionPreviaDTO, agrupados como en la plantilla 04. */
const VERIFICACION: { grupo: string; items: { clave: keyof VerificacionPrevia; etiqueta: string }[] }[] = [
  { grupo: 'Motor y fluidos', items: [
    { clave: 'aceiteMotor', etiqueta: 'Aceite de motor' },
    { clave: 'combustible', etiqueta: 'Combustible suficiente' },
    { clave: 'sistemaDireccion', etiqueta: 'Sistema de dirección' },
    { clave: 'bombaAchique', etiqueta: 'Bomba de achique' },
  ] },
  { grupo: 'Seguridad y comunicaciones', items: [
    { clave: 'chalecosSalvavidas', etiqueta: 'Chalecos salvavidas a bordo' },
    { clave: 'lucesNavegacion', etiqueta: 'Luces de navegación' },
    { clave: 'radioComunicacion', etiqueta: 'Radio de comunicación' },
  ] },
]
const VERIF_INICIAL: VerificacionPrevia = {
  aceiteMotor: true, combustible: true, sistemaDireccion: true, bombaAchique: true, lucesNavegacion: true, chalecosSalvavidas: true, radioComunicacion: true,
}
const SECCIONES = ['Información general', 'Tripulación', 'Recorrido', 'Verificación previa', 'Condiciones de operación'] as const
/** Al programar solo se asignan la embarcación, la hora y el recorrido (secciones 1 y 3). */
const SECCIONES_PROGRAMAR = [0, 2]

type Modo = 'AHORA' | 'PROGRAMAR'

/**
 * Plantilla 04 · Nueva bitácora de viaje. Tres usos:
 * - Zarpe ahora (POST /operaciones): la bitácora completa y el viaje queda en curso.
 * - Programar (POST /operaciones/programados): solo embarcación, recorrido y hora.
 * - Iniciar el zarpe de un viaje programado (/viajes/:id/zarpe → POST /operaciones/:id/zarpe): la embarcación
 *   y el recorrido vienen del viaje; se completa el resto cuando llega la hora.
 */
export function NuevaBitacoraPage() {
  const { id: programadoId } = useParams()
  const programado = useQuery({
    queryKey: ['operaciones', programadoId],
    queryFn: () => viajesService.obtener(programadoId!),
    enabled: !!programadoId,
  })
  if (programadoId && programado.isLoading) return <Pagina titulo="Iniciar zarpe"><Cargando alto={320} /></Pagina>
  if (programadoId && programado.error) {
    return <Pagina titulo="Iniciar zarpe"><Tarjeta><ErrorCarga error={programado.error} onReintentar={() => programado.refetch()} /></Tarjeta></Pagina>
  }
  if (programado.data && programado.data.estado !== 'PROGRAMADO') {
    return (
      <Pagina titulo="Iniciar zarpe" migas={[{ etiqueta: 'Operación' }, { etiqueta: 'Viajes', a: '/viajes' }, { etiqueta: programado.data.codigo }]}>
        <Alerta tono="info">El viaje {programado.data.codigo} ya zarpó. Sus acciones están en el detalle del viaje.</Alerta>
      </Pagina>
    )
  }
  return <FormularioBitacora key={programadoId ?? 'nueva'} programado={programado.data} />
}

/** Recorrido del viaje programado como códigos de embarcadero (la respuesta trae descripciones). */
const recorridoDe = (op?: OperacionResponse) => {
  const ruta = op?.ocupacion ?? []
  return { origen: ruta[0]?.embarcadero, destino: ruta[ruta.length - 1]?.embarcadero }
}

function FormularioBitacora({ programado }: { programado?: OperacionResponse }) {
  const { usuario } = useAuth()
  const navegar = useNavigate()
  const { avisar } = useAvisos()
  const queryClient = useQueryClient()
  const embarcaciones = useEmbarcaciones()
  const tripulacion = useTripulacionDisponible()

  const iniciando = !!programado
  const ahora = useAhora()
  const [params] = useSearchParams()
  const [modo, setModo] = useState<Modo>(params.get('programar') ? 'PROGRAMAR' : 'AHORA')
  const programando = !iniciando && modo === 'PROGRAMAR'
  const [embarcacionId, setEmbarcacionId] = useState(programado?.embarcacion.id ?? '')
  const [inicioInicial] = useState(ahoraLocal)
  const [inicio, setInicio] = useState(inicioInicial)
  const [tripulantes, setTripulantes] = useState<string[]>([])
  const [origen, setOrigen] = useState<Embarcaderos | ''>(recorridoDe(programado).origen ?? '')
  const [destino, setDestino] = useState<Embarcaderos | ''>(recorridoDe(programado).destino ?? '')
  const [estadoNave, setEstadoNave] = useState<EstadoNave>('BUENO')
  const [verificacion, setVerificacion] = useState<VerificacionPrevia>(VERIF_INICIAL)
  const [justificacion, setJustificacion] = useState('')
  const [clima, setClima] = useState<CondicionClimatica | ''>('')
  const [nivelRio, setNivelRio] = useState<NivelRio | ''>('')
  const [novedades, setNovedades] = useState<NovedadEditable[]>([])
  const [horometros, setHorometros] = useState<Record<string, string>>({})
  const [intentado, setIntentado] = useState(false)

  const motores = useMotores(embarcacionId || undefined)
  const embarcacion = embarcaciones.data?.find((e) => e.id === embarcacionId)
  const soyOperador = usuario?.rol === 'OPERADOR_EMBARCACION'

  // El operador que registra va a bordo: el backend lo agrega a la tripulación.
  const seleccion = useMemo(() => tripulacion.data?.filter((p) => tripulantes.includes(p.id)) ?? [], [tripulacion.data, tripulantes])
  const operadores = seleccion.filter((p) => p.rol === 'OPERADOR_EMBARCACION').length + (soyOperador && !tripulantes.includes(usuario!.personalId) ? 1 : 0)
  const guias = seleccion.filter((p) => p.rol === 'GUIA_TURISTICA').length
  const todoConforme = Object.values(verificacion).every(Boolean)

  const errores = useMemo(() => {
    const e: Record<string, string> = {}
    if (!embarcacionId) e.embarcacion = 'Seleccione la embarcación'
    else if (embarcacion && embarcacion.estado !== 'OPERATIVA') e.embarcacion = `La embarcación está ${ESTADO_EMBARCACION[embarcacion.estado].toLowerCase()}`
    if (!origen) e.origen = 'Seleccione el embarcadero de origen'
    if (!destino) e.destino = 'Seleccione el embarcadero de destino'
    if (origen && destino && origen === destino) e.destino = 'El destino debe ser distinto del origen'
    if (programando) {
      // Solo se asigna la embarcación, la hora y el recorrido; el resto se registra al zarpar
      if (!inicio) e.inicio = 'Indique la fecha y hora del viaje'
      else if (new Date(localAInstant(inicio)) <= new Date()) e.inicio = 'Para programar, la hora debe ser posterior a la actual'
      return { campos: e, novedades: {} }
    }
    if (operadores < 2) e.tripulacion = 'Se requieren 2 operadores de embarcación'
    else if (guias < 1) e.tripulacion = 'La tripulación debe incluir un guía de turismo (§7.1.4)'
    if (estadoNave === 'MALO') e.estadoNave = 'La embarcación no puede zarpar en estado malo'
    if (!verificacion.chalecosSalvavidas) e.verificacion = 'No es posible zarpar sin los chalecos salvavidas requeridos'
    else if (!todoConforme && !justificacion.trim()) e.justificacion = 'Hay puntos sin cumplir: indique la justificación para zarpar'
    if (!clima) e.clima = 'Seleccione la condición climática'
    if (!nivelRio) e.nivelRio = 'Seleccione el nivel del río'
    motores.data?.forEach((m) => {
      const v = horometros[m.id]
      if ((v === undefined || v === '') && m.horometroActual === null) e[`h-${m.id}`] = 'Registre la lectura inicial'
      else if (v && m.horometroActual !== null && Number(v) < m.horometroActual) e[`h-${m.id}`] = `No puede ser menor que ${decimal(m.horometroActual)} h`
    })
    const nov = validarNovedades(novedades)
    if (Object.keys(nov).length) e.novedades = 'Revise las novedades mecánicas'
    return { campos: e, novedades: nov }
  }, [programando, embarcacionId, embarcacion, inicio, operadores, guias, origen, destino, estadoNave, verificacion, todoConforme, justificacion, clima, nivelRio, motores.data, horometros, novedades])
  const err = (k: string) => (intentado ? errores.campos[k] : undefined)

  const visibles = programando ? SECCIONES_PROGRAMAR : SECCIONES.map((_, i) => i)
  const futuro = !programando && !!inicio && new Date(localAInstant(inicio)).getTime() > ahora + 60_000
  const completas = [
    !!embarcacionId && !errores.campos.embarcacion,
    !errores.campos.tripulacion,
    !!origen && !!destino && !errores.campos.destino,
    !errores.campos.verificacion && !errores.campos.justificacion && !errores.campos.estadoNave,
    !!clima && !!nivelRio && !errores.campos.novedades,
  ]

  const crear = useMutation({
    mutationFn: (d: CrearOperacionRequest) => {
      if (programando) {
        return viajesService.programar({ embarcacionId: d.embarcacionId, embarcaderoOrigen: d.embarcaderoOrigen,
          embarcaderoDestino: d.embarcaderoDestino, fechaHoraInicio: localAInstant(inicio) })
      }
      if (programado) {
        return viajesService.iniciarZarpe(programado.id, {
          fechaHoraInicio: d.fechaHoraInicio, estadoNave: d.estadoNave, verificacion: d.verificacion,
          justificacionVerificacion: d.justificacionVerificacion, condicionClimatica: d.condicionClimatica,
          condicionesMecanicas: d.condicionesMecanicas, nivelRio: d.nivelRio, tripulacionIds: d.tripulacionIds,
          lecturasHorometro: d.lecturasHorometro,
        })
      }
      return viajesService.crear(d)
    },
    onSuccess: (op) => {
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      queryClient.setQueryData(['operacion', op.id], op)
      queryClient.invalidateQueries({ queryKey: ['personal'] })
      avisar(programando
        ? `Viaje programado para el ${fechaHora(op.fechaHoraInicio)}: los pasajeros y novedades se registran cuando zarpe.`
        : 'Bitácora registrada: el viaje quedó en curso.')
      navegar(`/viajes/${op.id}`, { replace: true })
    },
  })

  const guardar = () => {
    setIntentado(true)
    if (Object.keys(errores.campos).length) return
    crear.mutate({
      embarcacionId,
      embarcaderoOrigen: origen as Embarcaderos,
      embarcaderoDestino: destino as Embarcaderos,
      fechaHoraInicio: instanteSiCambio(inicio, inicioInicial),
      estadoNave,
      verificacion,
      justificacionVerificacion: todoConforme ? null : justificacion.trim(),
      condicionClimatica: clima as CondicionClimatica,
      nivelRio: nivelRio as NivelRio,
      condicionesMecanicas: aDTO(novedades),
      tripulacionIds: tripulantes.length ? tripulantes : [usuario!.personalId],
      lecturasHorometro: Object.entries(horometros).filter(([, v]) => v !== '').map(([motorId, v]) => ({ motorId, lectura: Number(v) })),
    })
  }

  const titulo = programado ? `Iniciar zarpe · ${programado.codigo}` : programando ? 'Programar viaje' : 'Nueva bitácora de viaje'
  if (embarcaciones.isLoading || tripulacion.isLoading) return <Pagina titulo={titulo}><Cargando alto={320} /></Pagina>
  if (embarcaciones.error || tripulacion.error) {
    return <Pagina titulo={titulo}><Tarjeta><ErrorCarga error={embarcaciones.error ?? tripulacion.error} onReintentar={() => { embarcaciones.refetch(); tripulacion.refetch() }} /></Tarjeta></Pagina>
  }

  return (
    <Pagina
      titulo={titulo}
      migas={[{ etiqueta: 'Operación' }, { etiqueta: 'Viajes', a: '/viajes' },
        programado ? { etiqueta: programado.codigo, a: `/viajes/${programado.id}` } : { etiqueta: programando ? 'Programar viaje' : 'Nueva bitácora' }]}
      descripcion={programando
        ? <>Asigne la embarcación, el recorrido y la hora. La tripulación, la verificación previa, los pasajeros y las novedades se registran cuando llegue la hora del zarpe.</>
        : <>Registra la información del zarpe. Los campos con <span className="text-error">*</span> son obligatorios.</>}
    >
      {!programado && (
        <div className="flex flex-wrap items-center gap-3 mb-5">
          <span className="etiqueta">¿Cuándo zarpa?</span>
          <Segmentado etiqueta="Cuándo zarpa" valor={modo} onCambio={(m) => { setModo(m); setIntentado(false); if (m === 'AHORA') setInicio(inicioInicial) }}
            opciones={[{ valor: 'AHORA', etiqueta: 'Zarpa ahora' }, { valor: 'PROGRAMAR', etiqueta: 'Programar viaje' }]} />
        </div>
      )}
      {programado && (
        <Alerta tono="info" className="mb-5">
          Viaje programado para {fechaHora(programado.fechaHoraProgramada ?? programado.fechaHoraInicio)}: {EMBARCACION[programado.embarcacion.nombre]},
          {' '}{programado.embarcaderoOrigen} → {programado.embarcaderoDestino}. Complete la tripulación, la verificación y las condiciones para zarpar.
        </Alerta>
      )}
      <div className="grid lg:grid-cols-[280px_minmax(0,1fr)] gap-5 items-start">
        <Tarjeta className="lg:sticky lg:top-[96px]">
          <div>
            <h2 className="m-0 font-titulo text-[16px] font-normal text-noche">Secciones de la bitácora</h2>
            <p className="m-0 mt-0.5 text-[12px] text-texto-2">{visibles.filter((i) => completas[i]).length} de {visibles.length} secciones completas</p>
            <div className="h-1.5 mt-2 rounded-full bg-fondo overflow-hidden" aria-hidden>
              <div className="h-full bg-exito rounded-full transition-all" style={{ width: `${(visibles.filter((i) => completas[i]).length / visibles.length) * 100}%` }} />
            </div>
          </div>
          <ol className="m-0 p-0 list-none flex flex-col gap-1">
            {SECCIONES.map((s, i) => visibles.includes(i) && (
              <li key={s}>
                <a href={`#seccion-${visibles.indexOf(i) + 1}`} className="flex items-center gap-2.5 px-2.5 py-2 rounded-[10px] no-underline text-negro hover:bg-fondo text-[13.5px]">
                  {completas[i]
                    ? <CircleCheck className="size-[22px] text-white fill-exito" aria-label="Completa" />
                    : <span className="size-[22px] rounded-full border border-borde text-[12px] text-texto-2 flex items-center justify-center">{visibles.indexOf(i) + 1}</span>}
                  {s}
                </a>
              </li>
            ))}
          </ol>
          <Alerta tono="dorado">{programando
            ? 'El viaje queda programado. Cuando llegue la hora, el operador completa el zarpe desde el detalle del viaje.'
            : 'Se diligencia una bitácora por cada operación realizada. Los pasajeros se registran en taquilla.'}</Alerta>
        </Tarjeta>

        <div className="flex flex-col gap-5 min-w-0">
          <Seccion n={1} titulo="Información general del viaje" subtitulo="Datos de identificación de la operación">
            <div className="grid gap-4 sm:grid-cols-3">
              <Campo etiqueta="Embarcación" obligatorio error={err('embarcacion')}>
                {(p) => (
                  <Selector {...p} vacio="Seleccione…" value={embarcacionId} disabled={iniciando}
                    opciones={(embarcaciones.data ?? []).map((e) => ({ valor: e.id, etiqueta: `${EMBARCACION[e.nombre]}` }))}
                    onChange={(e) => { setEmbarcacionId(e.target.value); setHorometros({}) }} />
                )}
              </Campo>
              <Campo etiqueta={programando ? 'Fecha y hora programada' : 'Fecha y hora de zarpe'} obligatorio={programando}
                ayuda={programando ? 'Hora a la que zarpará la embarcación' : 'Si la deja vacía, se toma la hora actual'} error={err('inicio')}>
                {(p) => <Entrada {...p} type="datetime-local" value={inicio} min={programando ? ahoraLocal() : undefined} onChange={(e) => setInicio(e.target.value)} />}
              </Campo>
              <Campo etiqueta="Registrado por">{(p) => <Entrada {...p} bloqueado value={usuario?.nombre ?? ''} />}</Campo>
            </div>
            {futuro && (
              <Alerta tono="info" titulo="La hora de zarpe es posterior a la actual"
                accion={!iniciando && <Boton pequeno variante="secundario" icono={<CalendarClock className="size-4" />} onClick={() => setModo('PROGRAMAR')}>Programar</Boton>}>
                {iniciando ? 'Verifique la hora real de salida.' : 'Si el viaje aún no sale, prográmelo: los pasajeros y las novedades se registran cuando llegue la hora.'}
              </Alerta>
            )}
          </Seccion>

          {!programando && <Seccion n={2} titulo="Personal y tripulación" subtitulo="Operadores de embarcación y guías activos que no están en otro viaje en curso">
            {soyOperador && <Alerta tono="info">Usted queda a bordo automáticamente como operador de embarcación.</Alerta>}
            {!tripulacion.data?.length ? (
              <Alerta tono="aviso">No hay tripulantes disponibles en este momento.</Alerta>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2">
                {(['OPERADOR_EMBARCACION', 'GUIA_TURISTICA'] as const).map((rol) => (
                  <fieldset key={rol} className="m-0 p-3 rounded-[12px] border border-borde">
                    <legend className="px-1 font-titulo text-[13px] text-azul">{ROL[rol]}</legend>
                    <div className="flex flex-col gap-2">
                      {tripulacion.data!.filter((p) => p.rol === rol).map((p) => (
                        <label key={p.id} className="flex items-center gap-2.5 cursor-pointer text-[14px]">
                          <input type="checkbox" className="size-[18px] accent-azul" checked={tripulantes.includes(p.id) || (soyOperador && p.id === usuario?.personalId)}
                            disabled={soyOperador && p.id === usuario?.personalId}
                            onChange={(e) => setTripulantes((t) => (e.target.checked ? [...t, p.id] : t.filter((x) => x !== p.id)))} />
                          <Avatar nombre={`${p.nombres} ${p.apellidos}`} tamano={28} />
                          {p.nombres} {p.apellidos}
                        </label>
                      ))}
                    </div>
                  </fieldset>
                ))}
              </div>
            )}
            <div className="flex flex-wrap gap-2">
              <Insignia tono={operadores >= 2 ? 'ok' : 'warn'}>{operadores} de 2 operadores</Insignia>
              <Insignia tono={guias >= 1 ? 'ok' : 'warn'}>{guias} guía(s)</Insignia>
            </div>
            {err('tripulacion') && <p role="alert" className="m-0 text-[12px] text-error">{err('tripulacion')}</p>}
          </Seccion>}

          <Seccion n={programando ? 2 : 3} titulo="Recorrido" subtitulo="Las paradas intermedias se registran desde el detalle del viaje">
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo etiqueta="Embarcadero de origen" obligatorio error={err('origen')}>
              {(p) => (
                <Selector {...p} vacio="Seleccione…" value={origen} disabled={iniciando}
                  opciones={TERMINALES.map((e) => ({ valor: e, etiqueta: EMBARCADERO[e] }))}
                  onChange={(e) => {
                    const o = e.target.value as Embarcaderos
                    setOrigen(o)
                    setDestino(TERMINALES.find((x) => x !== o) ?? '')
                  }} />
              )}
            </Campo>
            <Campo etiqueta="Embarcadero de destino" obligatorio error={err('destino')}>
              {(p) => (
                <Selector {...p} vacio="Seleccione…" value={destino} disabled={iniciando}
                  opciones={TERMINALES.filter((x) => x !== origen).map((e) => ({ valor: e, etiqueta: EMBARCADERO[e] }))}
                  onChange={(e) => setDestino(e.target.value as Embarcaderos)} />
              )}
            </Campo>
          </div>
        </Seccion>

          {!programando && <Seccion n={4} titulo="Verificación previa a la navegación" subtitulo="Estado general de la embarcación y puntos de control antes de zarpar">
            <div className="flex flex-wrap items-center gap-3">
              <span className="etiqueta">Estado general de la embarcación <span className="text-error">*</span></span>
              <Segmentado etiqueta="Estado general" valor={estadoNave} onCambio={setEstadoNave} opciones={opciones(ESTADO_NAVE)} />
            </div>
            {err('estadoNave') && <p role="alert" className="m-0 text-[12px] text-error">{err('estadoNave')}</p>}
            <div className="grid gap-3 md:grid-cols-2">
              {VERIFICACION.map((g) => (
                <div key={g.grupo} className="rounded-[12px] bg-fondo p-3.5 flex flex-col gap-2.5">
                  <span className="font-titulo text-[13px] text-azul">{g.grupo}</span>
                  {g.items.map((it) => (
                    <div key={it.clave} className="flex items-center justify-between gap-2">
                      <Casilla etiqueta={it.etiqueta} checked={verificacion[it.clave]} onChange={(e) => setVerificacion((v) => ({ ...v, [it.clave]: e.target.checked }))} />
                      <Insignia tono={verificacion[it.clave] ? 'ok' : 'warn'}>{verificacion[it.clave] ? 'Conforme' : 'Revisar'}</Insignia>
                    </div>
                  ))}
                </div>
              ))}
            </div>
            {err('verificacion') && <Alerta tono="error">{err('verificacion')}</Alerta>}
            {!todoConforme && (
              <Campo etiqueta="Justificación para zarpar" obligatorio error={err('justificacion')}>
                {(p) => <AreaTexto {...p} maxLength={1000} value={justificacion} onChange={(e) => setJustificacion(e.target.value)} placeholder="Explique por qué es seguro zarpar con los puntos marcados como «Revisar»" />}
              </Campo>
            )}
            {!!motores.data?.length && (
              <div className="grid gap-4 sm:grid-cols-2">
                {motores.data.map((m) => (
                  <Campo key={m.id} etiqueta={`Horómetro inicial · ${nombreMotor(m.banda)}`} obligatorio={m.horometroActual === null}
                    ayuda={m.horometroActual !== null ? `Última lectura: ${decimal(m.horometroActual)} h. Déjelo vacío si no cambió.` : undefined}
                    error={err(`h-${m.id}`)}>
                    {(p) => <Entrada {...p} type="number" min={0} step="0.1" inputMode="decimal" sufijo="h" value={horometros[m.id] ?? ''} onChange={(e) => setHorometros((h) => ({ ...h, [m.id]: e.target.value }))} />}
                  </Campo>
                ))}
              </div>
            )}
          </Seccion>}

          {!programando && <Seccion n={5} titulo="Condiciones de operación" subtitulo="Clima, nivel del río y condiciones mecánicas al zarpar">
            <div className="flex flex-col gap-2">
              <span className="etiqueta">Condiciones climáticas observadas <span className="text-error">*</span></span>
              <Chips etiqueta="Condición climática" opciones={opciones(CONDICION_CLIMATICA)} valor={clima} onCambio={setClima} />
              {MALAS_CONDICIONES.includes(clima as CondicionClimatica) 
              && (<Alerta tono="dorado">Las condiciones climáticas son desfavorables. Verifique que la embarcación pueda zarpar. En caso de que sea un viaje programado, suspéndalo.</Alerta>)}
              {err('clima') && <p role="alert" className="m-0 text-[12px] text-error">{err('clima')}</p>}
            </div>
            <div className="grid gap-4 sm:grid-cols-3">
              <Campo etiqueta="Nivel del río" obligatorio error={err('nivelRio')}>
                {(p) => <Selector {...p} vacio="Seleccione…" opciones={opciones(NIVEL_RIO)} value={nivelRio} onChange={(e) => setNivelRio(e.target.value as NivelRio)} />}
              </Campo>
            </div>
            <div className="flex flex-col gap-2">
              <span className="etiqueta">Condiciones mecánicas y operacionales</span>
              <NovedadesMecanicas valor={novedades} onCambio={setNovedades} errores={intentado ? errores.novedades : undefined} />
            </div>
            <Alerta tono="info">Los abastecimientos de combustible hechos desde el viaje anterior quedan asociados a esta bitácora automáticamente (R16).</Alerta>
          </Seccion>}

          <Tarjeta className="!flex-row flex-wrap items-center gap-3 sm:sticky sm:bottom-3 z-10 shadow-flotante">
            <p className="m-0 flex-1 min-w-[220px] flex items-start gap-2 text-[12.5px] text-texto-2">
              <Info className="size-4 flex-none mt-px" aria-hidden />
              {programando
                ? 'Al guardar, el viaje queda programado. Se puede cambiar la embarcación o la hora, o cancelarlo, desde su detalle.'
                : 'Al guardar, el viaje queda en curso. Las paradas, novedades y el cierre se registran desde su detalle.'}
            </p>
            {intentado && Object.keys(errores.campos).length > 0 && <span className="text-[12.5px] text-error font-bold">Revise {Object.keys(errores.campos).length} campo(s)</span>}
            <Boton variante="fantasma" onClick={() => navegar(programado ? `/viajes/${programado.id}` : '/viajes')}>Cancelar</Boton>
            <Boton variante="institucional" icono={programando ? <CalendarClock className="size-4" /> : <Check className="size-4" />} cargando={crear.isPending} onClick={guardar}>
              {programando ? 'Programar viaje' : programado ? 'Registrar zarpe' : 'Guardar bitácora'}
            </Boton>
            {crear.error && <div className="basis-full"><ErrorFormulario error={crear.error} /></div>}
          </Tarjeta>
        </div>
      </div>
    </Pagina>
  )
}

function Seccion({ n, titulo, subtitulo, children }: { n: number; titulo: string; subtitulo?: string; children: ReactNode }) {
  return (
    <Tarjeta id={`seccion-${n}`} className={cn('scroll-mt-[96px]')}>
      <PasoTarjeta numero={n} titulo={titulo} subtitulo={subtitulo} />
      {children}
    </Tarjeta>
  )
}
