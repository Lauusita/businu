import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Accessibility, ArrowRight, Bike, Check, CircleCheck, History, Minus, Plus, Route, Ship, UsersRound, X } from 'lucide-react'
import { Pagina } from '../../app/layouts/Pagina'
import { Cargando, ErrorCarga, ErrorFormulario, Vacio } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Boton } from '../../components/ui/Boton'
import { Campo, Entrada, Selector } from '../../components/ui/Campo'
import { cn } from '../../components/ui/cn'
import { Insignia } from '../../components/ui/Insignia'
import { Dato, EncabezadoTarjeta, Tarjeta } from '../../components/ui/Tarjeta'
import { useAbiertas } from '../../hooks/consultas'
import { usePermiso } from '../../hooks/usePermiso'
import { usuariosService } from '../../services/modules/usuarios.service'
import { viajesService } from '../../services/modules/viajes.service'
import type { OperacionResponse, UsuarioRequest } from '../../types/api'
import {
  EMBARCACION, EMBARCADERO, EMBARCADEROS, GRUPO_ETARIO, MOTIVO_VIAJE, MOTIVO_VIAJE_AYUDA, TIPO_DISCAPACIDAD, TIPO_DISCAPACIDAD_AYUDA, embarcaderoDesdeDescripcion,
  type Embarcaderos, type GrupoEtario, type MotivoViaje, type Sexo, type TipoDiscapacidad,
} from '../../types/enums'
import { entero, hora, hoyISO, localAInstant } from '../../utils/formato'
import { Chips } from '../../components/ui/Selecciones'
import { BarraOcupacion, PasoDesembarque } from '../operacion/Desembarque'
import { paradaRegistrada, puntoActual, refrescoSiEnCurso } from '../operacion/desembarque-utils'

const GRUPOS = Object.keys(GRUPO_ETARIO) as GrupoEtario[]
const MOTIVOS = Object.keys(MOTIVO_VIAJE) as MotivoViaje[]
const DISCAPACIDADES = Object.keys(TIPO_DISCAPACIDAD) as TipoDiscapacidad[]
type Conteo<K extends string> = Partial<Record<K, number>>

const suma = (c: Conteo<string>) => Object.values(c).reduce<number>((s, v) => s + (v ?? 0), 0)
/** Solo las categorías con usuarios: el backend no necesita los ceros. */
const sinCeros = <K extends string>(c: Conteo<K>) => Object.fromEntries(Object.entries(c).filter(([, v]) => v)) as Conteo<K>

/** Tramo del viaje en su sentido (origen → destino), según el orden de los embarcaderos sobre el río. */
function tramo(op: OperacionResponse): Embarcaderos[] {
  const o = embarcaderoDesdeDescripcion(op.embarcaderoOrigen)
  const d = embarcaderoDesdeDescripcion(op.embarcaderoDestino)
  if (!o || !d) return []
  const io = EMBARCADEROS.indexOf(o)
  const id = EMBARCADEROS.indexOf(d)
  const lista = EMBARCADEROS.slice(Math.min(io, id), Math.max(io, id) + 1)
  return io <= id ? lista : lista.reverse()
}

/**
 * Plantilla 12 · Registro de usuarios en taquilla (POST /pasajeros, numeral 4.2).
 * Página para la taquilla: se elige el embarcadero y el viaje en curso.
 */
export function RegistroUsuariosPage() {
  const veCaracterizacion = usePermiso('usuarios.caracterizacion')
  return (
    <Pagina
      titulo="Registro de usuarios"
      migas={[{ etiqueta: 'Usuarios' }, { etiqueta: 'Registro' }]}
      descripcion="Registro de cada abordaje."
      acciones={veCaracterizacion && <Boton variante="secundario" a="/usuarios">Ver caracterización <ArrowRight className="size-4" /></Boton>}
    >
      <RegistroUsuarios />
    </Pagina>
  )
}

/**
 * Registro de un abordaje: un grupo de usuarios que sube en un embarcadero a un viaje.
 * El backend (Usuario.validar) recibe tres distribuciones independientes —por sexo, por grupo
 * etario y por destino— y cada una debe sumar el total de usuarios del abordaje.
 * - Sin `viajeFijo` (taquilla): se elige el embarcadero de abordaje y el viaje en curso.
 * - Con `viajeFijo` (dentro de la bitácora): el viaje ya está definido y el abordaje se limita al
 *   origen y a las paradas intermedias del recorrido.
 */
export function RegistroUsuarios({ viajeFijo, onRegistrado }: { viajeFijo?: OperacionResponse; onRegistrado?: () => void }) {
  const queryClient = useQueryClient()
  const { avisar } = useAvisos()
  const [abordajeElegido, setAbordaje] = useState<Embarcaderos | ''>('')
  const [operacionElegida, setOperacionId] = useState(viajeFijo?.id ?? '')
  const [fechaHora, setFechaHora] = useState('')
  // Viaje suspendido o finalizado: se registran después los pasajeros que no alcanzaron a registrarse
  const suspendido = viajeFijo?.estado === 'SUSPENDIDA'
  const terminado = suspendido || viajeFijo?.estado === 'FINALIZADA'
  // En la bitácora, el embarcadero por defecto es donde está la embarcación ahora (origen o última parada);
  // en un viaje que ya terminó, el origen
  const abordaje = abordajeElegido || (viajeFijo ? (terminado ? tramo(viajeFijo)[0] : puntoActual(viajeFijo)) ?? '' : '')
  const abiertas = useAbiertas(viajeFijo ? undefined : abordaje || undefined)
  // Si por ese embarcadero pasa un solo viaje en curso, se toma sin preguntar
  const operacionId = operacionElegida || (!viajeFijo && abordaje && abiertas.data?.length === 1 ? abiertas.data[0].id : '')
  const op = useQuery({ queryKey: ['operacion', operacionId], queryFn: () => viajesService.obtener(operacionId), enabled: !!operacionId,
    refetchInterval: (c) => refrescoSiEnCurso(c.state.data) })

  // Tres conteos independientes
  const [porSexo, setPorSexo] = useState<Conteo<Sexo>>({})
  const [porGrupo, setPorGrupo] = useState<Conteo<GrupoEtario>>({})
  const [porMotivo, setPorMotivo] = useState<Conteo<MotivoViaje>>({})
  const [porDestino, setPorDestino] = useState<Conteo<Embarcaderos>>({})
  // Entrada trasera: subconjuntos del total (no tienen que sumarlo)
  const [conBicicleta, setConBicicleta] = useState(0)
  // Niños de meses hasta 2 años cargados en brazos: cuentan como usuarios pero no ocupan puesto
  const [enBrazos, setEnBrazos] = useState(0)
  const [porDiscapacidad, setPorDiscapacidad] = useState<Conteo<TipoDiscapacidad>>({})

  // Embarcaderos de abordaje: en la bitácora, el origen y las paradas intermedias (nunca el destino)
  // En un viaje suspendido, solo donde la embarcación alcanzó a pasar antes de la suspensión
  const abordajes = viajeFijo
    ? tramo(viajeFijo).slice(0, -1).filter((e, i) => !suspendido || i === 0 || paradaRegistrada(viajeFijo, e))
    : EMBARCADEROS
  // Destinos posibles: los embarcaderos que siguen al abordaje en el sentido del viaje
  const recorrido = op.data ? tramo(op.data) : []
  const posibles = abordaje && recorrido.includes(abordaje) ? recorrido.slice(recorrido.indexOf(abordaje) + 1) : []
  const destinoUnico = posibles.length === 1 ? posibles[0] : undefined
  // Con varios destinos solo se cuentan los que bajan antes; el resto va al destino final
  const destinoFinal = posibles.at(-1)
  const intermedios = posibles.slice(0, -1)

  // El total lo da el conteo por sexo; los otros dos deben coincidir con él
  const total = suma(porSexo)
  const totalGrupos = suma(porGrupo)
  const totalMotivos = suma(porMotivo)
  const bajanAntes = suma(Object.fromEntries(intermedios.map((d) => [d, porDestino[d] ?? 0])))
  const alFinal = Math.max(0, total - bajanAntes)
  const destinos: Conteo<Embarcaderos> = destinoUnico ? { [destinoUnico]: total }
    : destinoFinal ? { ...Object.fromEntries(intermedios.map((d) => [d, porDestino[d] ?? 0])), [destinoFinal]: alFinal } : {}
  const totalDestinos = bajanAntes > total ? bajanAntes : suma(destinos)
  const listoBase = !!abordaje && !!operacionId
  const totalDiscapacidad = suma(porDiscapacidad)
  // Ocupación al zarpar de este embarcadero (ya descuenta los que bajaron aquí)
  const tramoAbordaje = op.data?.ocupacion?.find((t) => t.embarcadero === abordaje)
  const cupo = op.data && tramoAbordaje ? Math.max(0, op.data.capacidadPasajeros - tramoAbordaje.puestosAlZarpar) : undefined
  // Puestos que ocupa este abordaje: los niños en brazos no ocupan puesto
  const primeraInfancia = porGrupo.PRIMERA_INFANCIA ?? 0
  const brazos = Math.min(enBrazos, primeraInfancia)
  const puestos = total - brazos
  const errorBrazos = brazos > puestos ? 'Cada niño en brazos debe ir cargado por otro pasajero' : undefined
  // Puestos libres del apoya bicicletas al zarpar de este embarcadero
  const cupoBicis = op.data && tramoAbordaje ? Math.max(0, op.data.capacidadBicicletas - tramoAbordaje.bicicletasAlZarpar) : undefined
  const bicisExcedidas = cupoBicis !== undefined && conBicicleta > cupoBicis
  const accesoValido = conBicicleta <= total && totalDiscapacidad <= total && !bicisExcedidas && !errorBrazos
  const cuadra = total > 0 && totalGrupos === total && totalMotivos === total && totalDestinos === total && accesoValido
  const intermedia = !!tramoAbordaje?.paradaIntermedia

  const limpiar = () => {
    setPorSexo({})
    setPorGrupo({})
    setPorMotivo({})
    setPorDestino({})
    setConBicicleta(0)
    setEnBrazos(0)
    setPorDiscapacidad({})
  }

  const registrar = useMutation({
    mutationFn: (d: UsuarioRequest) => usuariosService.registrar(d),
    onSuccess: (r) => {
      queryClient.invalidateQueries({ queryKey: ['pasajeros'] })
      queryClient.invalidateQueries({ queryKey: ['operacion', operacionId] })
      queryClient.invalidateQueries({ queryKey: ['operaciones'] })
      avisar(`Abordaje registrado: ${entero(r.usuariosTransportados)} usuario(s).`)
      limpiar()
      onRegistrado?.()
    },
  })

  const enviar = () => {
    if (!listoBase || !cuadra) return
    registrar.mutate({
      fechaHora: fechaHora ? localAInstant(fechaHora) : null,
      operacionId,
      embarcaderoAbordaje: abordaje as Embarcaderos,
      usuariosTransportados: total,
      porSexo: sinCeros(porSexo),
      porGrupoEtario: sinCeros(porGrupo),
      porDestino: sinCeros(destinos),
      porMotivoViaje: sinCeros(porMotivo),
      conBicicleta,
      enBrazos: brazos,
      porDiscapacidad: sinCeros(porDiscapacidad),
    })
  }

  const formulario = (
      <div className="flex flex-col gap-5 min-w-0">
        <Tarjeta>
          <EncabezadoTarjeta
            titulo={viajeFijo ? 'Embarcadero de abordaje' : 'Embarcadero y viaje'}
            subtitulo={viajeFijo ? 'Seleccione dónde abordan los usuarios de este viaje' : 'Seleccione dónde está registrando y el viaje que está abordando'}
            // acciones={op.data && <Insignia tono="info">Viaje {op.data.codigo} · abordando</Insignia>}
          />
          <div className={`grid gap-4 ${viajeFijo ? 'sm:grid-cols-2' : 'sm:grid-cols-3'}`}>
            {viajeFijo ? (
              <div className="flex flex-col gap-1.5">
                <span className="etiqueta">¿Dónde suben?</span>
                <Chips etiqueta="Embarcadero de abordaje" valor={abordaje || null}
                  opciones={abordajes.map((e) => ({ valor: e, etiqueta: EMBARCADERO[e] + (terminado || e === abordajes[0] || paradaRegistrada(viajeFijo, e) ? '' : ' · llegada pendiente') }))}
                  onCambio={(e) => { setAbordaje(e); setPorDestino({}) }} />
              </div>
            ) : (
              <Campo etiqueta="Embarcadero de abordaje" obligatorio>
                {(p) => (
                  <Selector {...p} vacio="Seleccione…" value={abordaje}
                    opciones={abordajes.map((e) => ({ valor: e, etiqueta: EMBARCADERO[e] }))}
                    onChange={(e) => {
                      setAbordaje(e.target.value as Embarcaderos)
                      setOperacionId('')
                      setPorDestino({})
                    }} />
                )}
              </Campo>
            )}
            {!viajeFijo && (
              <Campo etiqueta="Viaje en curso" obligatorio ayuda={abordaje && !abiertas.isLoading && !abiertas.data?.length ? 'No hay viajes en curso que pasen por este embarcadero' : undefined}>
                {(p) => (
                  <Selector {...p} disabled={!abordaje} vacio={!abordaje ? 'Elija el embarcadero' : abiertas.isLoading ? 'Cargando…' : 'Seleccione…'} value={operacionId}
                    onChange={(e) => { setOperacionId(e.target.value); setPorDestino({}) }}
                    opciones={(abiertas.data ?? []).map((o) => ({ valor: o.id, etiqueta: `${o.codigo} · ${EMBARCACION[o.embarcacion]} · ${hora(o.fechaHoraInicio)}` }))} />
                )}
              </Campo>
            )}
            <Campo etiqueta="Fecha y hora" ayuda={terminado ? 'Vacía = hora de salida de ese embarcadero' : 'Vacía = ahora'}>
              {(p) => <Entrada {...p} type="datetime-local" value={fechaHora} onChange={(e) => setFechaHora(e.target.value)} />}
            </Campo>
          </div>
          {!viajeFijo && abiertas.error && <ErrorCarga error={abiertas.error} />}
        </Tarjeta>

        {op.data && abordaje && <PasoDesembarque op={op.data} parada={abordaje} />}

        <Tarjeta>
          <EncabezadoTarjeta titulo={intermedia ? '2 · Usuarios que suben' : 'Usuarios del abordaje'} icono={<UsersRound />}
            subtitulo="Cuente por separado cuántas mujeres y hombres suben, sus edades, por qué viajan y a dónde van. Cada conteo debe sumar el total."
            acciones={cupo !== undefined && <Insignia tono={puestos > cupo ? 'err' : cupo === 0 ? 'warn' : 'ok'}>Cupo: {entero(cupo)} puesto(s)</Insignia>} />

          <Bloque titulo="Sexo" detalle={`Total del abordaje: ${entero(total)}`} correcto={total > 0}>
            <div className="grid gap-3 sm:grid-cols-2">
              <Contador etiqueta="Mujeres" valor={porSexo.FEMENINO ?? 0} onCambio={(v) => setPorSexo((x) => ({ ...x, FEMENINO: v }))} grande />
              <Contador etiqueta="Hombres" valor={porSexo.MASCULINO ?? 0} onCambio={(v) => setPorSexo((x) => ({ ...x, MASCULINO: v }))} grande />
            </div>
          </Bloque>

          <Bloque titulo="Grupo etario" detalle={`${entero(totalGrupos)} de ${entero(total)}`} correcto={total > 0 && totalGrupos === total}
            error={total > 0 && totalGrupos > total ? 'Hay más edades que usuarios' : undefined}>
            <div className="grid gap-x-6 gap-y-2.5 sm:grid-cols-2">
              {GRUPOS.map((g) => (
                <Contador key={g} etiqueta={GRUPO_ETARIO[g]} valor={porGrupo[g] ?? 0} onCambio={(v) => setPorGrupo((x) => ({ ...x, [g]: v }))} />
              ))}
            </div>
            {primeraInfancia > 0 && (
              <div className="flex flex-col gap-1.5 rounded-[12px] border border-dashed border-borde px-3.5 py-3">
                <Contador etiqueta="De ellos, cargados en brazos" ayuda="Niños de meses hasta 2 años: viajan en brazos y no ocupan puesto"
                  valor={brazos} onCambio={(v) => setEnBrazos(Math.min(v, primeraInfancia))} />
                {errorBrazos && <p role="alert" className="m-0 text-[12.5px] text-error">{errorBrazos}.</p>}
              </div>
            )}
          </Bloque>

          <Bloque titulo="Motivo de viaje" detalle={`${entero(totalMotivos)} de ${entero(total)}`} correcto={total > 0 && totalMotivos === total}
            error={total > 0 && totalMotivos > total ? 'Hay más motivos que usuarios' : undefined}>
            <div className="grid gap-x-6 gap-y-2.5 sm:grid-cols-2">
              {MOTIVOS.map((m) => (
                <Contador key={m} etiqueta={MOTIVO_VIAJE[m]} ayuda={MOTIVO_VIAJE_AYUDA[m]} valor={porMotivo[m] ?? 0} onCambio={(v) => setPorMotivo((x) => ({ ...x, [m]: v }))} />
              ))}
            </div>
          </Bloque>

          <Bloque titulo="Destino" detalle={destinoUnico || !total ? undefined : `${entero(totalDestinos)} de ${entero(total)}`} correcto={total > 0 && totalDestinos === total}
            error={total > 0 && totalDestinos > total ? 'Bajan antes más usuarios de los que suben' : undefined}>
            {!listoBase ? (
              <p className="m-0 text-[13px] text-texto-2">Seleccione el embarcadero y el viaje para ver los destinos posibles.</p>
            ) : destinoUnico ? (
              <p className="m-0 text-[13.5px]">Todos los usuarios van a <b>{EMBARCADERO[destinoUnico]}</b>.</p>
            ) : destinoFinal && (
              <div className="flex flex-col gap-2.5">
                <p className="m-0 text-[12.5px] text-texto-2">Cuente solo los que bajan antes; los demás van a {EMBARCADERO[destinoFinal]}.</p>
                <div className="grid gap-x-6 gap-y-2.5 sm:grid-cols-2">
                  {intermedios.map((d) => (
                    <Contador key={d} etiqueta={`Bajan en ${EMBARCADERO[d]}`} valor={porDestino[d] ?? 0} onCambio={(v) => setPorDestino((x) => ({ ...x, [d]: v }))} />
                  ))}
                </div>
                <div className="flex items-center justify-between rounded-[12px] bg-fondo px-3.5 py-2.5 text-[13.5px]">
                  <span>Van a <b>{EMBARCADERO[destinoFinal]}</b></span>
                  <b className="font-titulo text-[20px] text-noche">{entero(alFinal)}</b>
                </div>
              </div>
            )}
          </Bloque>

          <Bloque titulo="Entrada trasera" detalle={total > 0 ? 'Solo si aplica · no tiene que sumar el total' : undefined} correcto={false}
            error={conBicicleta > total ? 'Hay más bicicletas que usuarios'
              : bicisExcedidas ? `Apoya bicicletas: solo quedan ${entero(cupoBicis)} puesto(s)`
              : totalDiscapacidad > total ? 'Hay más personas con discapacidad que usuarios' : undefined}>
            <div className="flex flex-col gap-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="flex items-center gap-2 text-[13px] text-texto-2"><Bike className="size-4 text-azul flex-none" aria-hidden />Usuarios que suben con bicicleta (usan el apoya bicicletas)</span>
                {cupoBicis !== undefined && op.data && (
                  <Insignia tono={bicisExcedidas ? 'err' : cupoBicis === 0 ? 'warn' : 'ok'}>
                    Puestos libres: {entero(cupoBicis)} de {entero(op.data.capacidadBicicletas)}
                  </Insignia>
                )}
              </div>
              <Contador etiqueta="Con bicicleta" valor={conBicicleta} onCambio={setConBicicleta} grande />
              {bicisExcedidas && (
                <p className="m-0 text-[12.5px] text-error">
                  El apoya bicicletas tiene {entero(op.data?.capacidadBicicletas ?? 0)} puestos y quedan {entero(cupoBicis)}.
                  {intermedia ? ' Si bajaron pasajeros con bicicleta en esta parada, regístrelos arriba en el desembarque.' : ''}
                </p>
              )}
              <div className="flex items-center gap-2 text-[13px] text-texto-2 pt-1"><Accessibility className="size-4 text-azul flex-none" aria-hidden />Usuarios con discapacidad (cuente a cada persona una sola vez)</div>
              <div className="grid gap-x-6 gap-y-2.5 sm:grid-cols-2">
                {DISCAPACIDADES.map((t) => (
                  <Contador key={t} etiqueta={TIPO_DISCAPACIDAD[t]} ayuda={TIPO_DISCAPACIDAD_AYUDA[t]} valor={porDiscapacidad[t] ?? 0}
                    onCambio={(v) => setPorDiscapacidad((x) => ({ ...x, [t]: v }))} />
                ))}
              </div>
              {totalDiscapacidad > 0 && <p className="m-0 text-[12.5px] text-texto-2">Con discapacidad en este abordaje: <b className="text-negro">{entero(totalDiscapacidad)}</b></p>}
            </div>
          </Bloque>

          <div className="flex flex-col sm:flex-row sm:flex-wrap sm:items-center justify-between gap-3 border-t border-borde pt-4">
            <span className="text-[14px]">
              Total del abordaje: <b className="font-titulo text-[20px] text-noche align-middle">{entero(total)}</b> usuario(s)
              {brazos > 0 && <span className="text-texto-2"> · ocupan {entero(puestos)} puesto(s), {entero(brazos)} en brazos</span>}
            </span>
            <div className="flex flex-col-reverse sm:flex-row gap-2 [&>button]:w-full sm:[&>button]:w-auto">
              <Boton variante="fantasma" icono={<X className="size-4" />} disabled={!total && !totalGrupos && !totalMotivos && !suma(porDestino) && !conBicicleta && !enBrazos && !totalDiscapacidad} onClick={limpiar}>Limpiar</Boton>
              <Boton variante="institucional" icono={<Check className="size-4" />} disabled={!listoBase || !cuadra} cargando={registrar.isPending} onClick={enviar}>
                Registrar abordaje
              </Boton>
            </div>
          </div>
          {cupo !== undefined && puestos > cupo && (
            <p className="m-0 text-[12.5px] text-error text-right">
              Solo hay cupo para {entero(cupo)} puesto(s) (los niños en brazos no ocupan puesto).{intermedia ? ' Si bajaron pasajeros en esta parada, regístrelos arriba primero.' : ''}
            </p>
          )}
          {!listoBase && total > 0 && <p className="m-0 text-[12.5px] text-advertencia text-right">Falta seleccionar el embarcadero{viajeFijo ? '' : ' y el viaje'}.</p>}
          <ErrorFormulario error={registrar.error} />
        </Tarjeta>
      </div>
  )

  // Dentro de la bitácora (modal de embarque) basta el formulario: el viaje ya está a la vista
  if (viajeFijo) return formulario

  return (
    <div className="grid xl:grid-cols-[minmax(0,1.65fr)_minmax(0,1fr)] gap-5 items-start">
      {formulario}

      <div className="flex flex-col gap-5 min-w-0">
        <Tarjeta>
          <EncabezadoTarjeta titulo="Viaje en abordaje" icono={<Route />} />
          {!operacionId ? <p className="m-0 text-[13px] text-texto-2">Seleccione un viaje en curso.</p> : op.isLoading ? <Cargando alto={60} /> : op.error ? <ErrorCarga error={op.error} /> : op.data && (
            <>
              <div className="flex items-center gap-2 font-bold"><Ship className="size-4 text-azul" />{EMBARCACION[op.data.embarcacion.nombre]} · {op.data.codigo}</div>
              <div className="text-[13px] text-texto-2">{op.data.embarcaderoOrigen} → {op.data.embarcaderoDestino}</div>
              <div className="flex items-end justify-between">
                <span className="text-[12px] text-texto-2">Registrados en el viaje</span>
                <span className="font-titulo text-[28px] text-noche">{entero(op.data.totalUsuariosTransportados)}</span>
              </div>
              {tramoAbordaje && tramoAbordaje.embarcadero !== op.data.ocupacion?.at(-1)?.embarcadero && (
                <>
                  <BarraOcupacion aBordo={tramoAbordaje.puestosAlZarpar} capacidad={op.data.capacidadPasajeros}
                    etiqueta={`Puestos ocupados al zarpar de ${tramoAbordaje.descripcion}${tramoAbordaje.enBrazosAlZarpar ? ` · ${tramoAbordaje.enBrazosAlZarpar} en brazos` : ''}`} />
                  <BarraOcupacion aBordo={tramoAbordaje.bicicletasAlZarpar} capacidad={op.data.capacidadBicicletas} etiqueta="Bicicletas en el apoya bicicletas" />
                </>
              )}
            </>
          )}
        </Tarjeta>
        <HoyEnEmbarcadero embarcadero={abordaje || undefined} />
      </div>
    </div>
  )
}

/** Sección de un conteo con su estado: cuadra (verde), le faltan o le sobran usuarios. */
function Bloque({ titulo, detalle, correcto, error, children }: { titulo: string; detalle?: string; correcto: boolean; error?: string; children: React.ReactNode }) {
  return (
    <section className="flex flex-col gap-3 rounded-[14px] border border-borde p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="font-titulo text-[15px] text-noche">{titulo}</span>
        {detalle && (
          <span className={cn('inline-flex items-center gap-1.5 text-[12.5px] font-bold', error ? 'text-error' : correcto ? 'text-exito' : 'text-texto-2')}>
            {correcto && !error && <CircleCheck className="size-4" aria-hidden />}
            {error ?? detalle}
          </span>
        )}
      </div>
      {children}
    </section>
  )
}

function Contador({ etiqueta, ayuda, valor, onCambio, grande }: { etiqueta: string; ayuda?: string; valor: number; onCambio: (v: number) => void; grande?: boolean }) {
  return (
    <div className={cn('flex items-center gap-3', grande && 'rounded-[12px] bg-fondo px-3.5 py-3')}>
      <span className={cn('flex-1 min-w-0', grande ? 'font-bold text-[15px]' : 'text-[13.5px]')}>
        {etiqueta}
        {ayuda && <span className="block text-[11.5px] text-texto-2 font-normal">{ayuda}</span>}
      </span>
      <button type="button" aria-label={`Restar en ${etiqueta}`} disabled={valor === 0} onClick={() => onCambio(Math.max(0, valor - 1))}
        className="size-11 sm:size-8 flex-none rounded-[10px] border border-borde bg-white text-noche flex items-center justify-center cursor-pointer disabled:opacity-40"><Minus className="size-4" /></button>
      <input aria-label={etiqueta} type="number" min={0} inputMode="numeric" value={valor}
        onFocus={(e) => e.target.select()}
        onChange={(e) => onCambio(Math.max(0, Math.floor(Number(e.target.value) || 0)))}
        className={cn('text-center font-titulo text-noche bg-transparent border-0 outline-none [appearance:textfield]', grande ? 'w-14 text-[22px]' : 'w-12 text-[18px]')} />
      <button type="button" aria-label={`Sumar en ${etiqueta}`} onClick={() => onCambio(valor + 1)}
        className="size-11 sm:size-8 flex-none rounded-[10px] bg-azul text-white flex items-center justify-center cursor-pointer"><Plus className="size-4" /></button>
    </div>
  )
}

function HoyEnEmbarcadero({ embarcadero }: { embarcadero?: Embarcaderos }) {
  const q = useQuery({
    queryKey: ['pasajeros', { fecha: hoyISO(), puertoAbordaje: embarcadero }, 'hoy'],
    queryFn: () => usuariosService.listar({ fecha: hoyISO(), puertoAbordaje: embarcadero }, { size: 100 }),
    enabled: !!embarcadero,
  })
  const registros = q.data?.content ?? []
  const sumar = (f: (u: (typeof registros)[number]) => number) => registros.reduce((s, u) => s + f(u), 0)
  return (
    <>
      <Tarjeta>
        <EncabezadoTarjeta titulo="Hoy en este embarcadero" icono={<UsersRound />} />
        {!embarcadero ? <p className="m-0 text-[13px] text-texto-2">Seleccione el embarcadero.</p> : q.isLoading ? <Cargando alto={60} /> : q.error ? <ErrorCarga error={q.error} /> : (
          <div className="grid grid-cols-2 gap-4">
            <Dato etiqueta="Usuarios registrados">{entero(sumar((u) => u.usuariosTransportados))}</Dato>
            <Dato etiqueta="Abordajes registrados">{entero(registros.length)}</Dato>
            <Dato etiqueta="Mujeres">{entero(sumar((u) => u.porSexo?.FEMENINO ?? 0))}</Dato>
            <Dato etiqueta="Hombres">{entero(sumar((u) => u.porSexo?.MASCULINO ?? 0))}</Dato>
            <Dato etiqueta="Con bicicleta">{entero(sumar((u) => u.conBicicleta ?? 0))}</Dato>
            <Dato etiqueta="Con discapacidad">{entero(sumar((u) => u.conDiscapacidad ?? 0))}</Dato>
          </div>
        )}
      </Tarjeta>
      <Tarjeta sinRelleno>
        <div className="p-5 pb-3"><EncabezadoTarjeta titulo="Últimos registros" icono={<History />} /></div>
        {!embarcadero ? null : !registros.length ? <Vacio titulo="Sin registros hoy" /> : (
          <div className="overflow-x-auto">
            <table className="tabla">
              <thead><tr><th>Hora</th><th className="text-right">Usuarios</th><th>Destinos</th></tr></thead>
              <tbody>
                {registros.slice(0, 8).map((u) => (
                  <tr key={u.id}>
                    <td>{hora(u.fechaHora)}</td>
                    <td className="text-right font-bold">{entero(u.usuariosTransportados)}</td>
                    <td>{Object.entries(u.porDestino ?? {}).filter(([, v]) => v).map(([k]) => EMBARCADERO[k as Embarcaderos]).join(', ')}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Tarjeta>
    </>
  )
}