import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, Bike, Minus, Plus, Trash2, UsersRound } from 'lucide-react'
import { ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Boton } from '../../components/ui/Boton'
import { cn } from '../../components/ui/cn'
import { Modal } from '../../components/ui/Modal'
import { EncabezadoTarjeta, Tarjeta } from '../../components/ui/Tarjeta'
import { usePermiso } from '../../hooks/usePermiso'
import { viajesService } from '../../services/modules/viajes.service'
import type { OcupacionTramo, OperacionResponse } from '../../types/api'
import type { Embarcaderos } from '../../types/enums'
import { entero, hora } from '../../utils/formato'
import { paradaRegistrada, paradasIntermedias } from './desembarque-utils'

const tramoDe = (op: OperacionResponse, e: Embarcaderos) => op.ocupacion?.find((t) => t.embarcadero === e)

/** Cuántos pueden bajar todavía en la parada: los que venían menos los ya registrados. */
const maximoDesembarque = (t: OcupacionTramo) => Math.max(0, t.aBordoAlLlegar - (t.bajanRegistrados ? t.bajan : 0))

/**
 * Bicicletas que todavía pueden bajar en la parada: las que venían a bordo (las que quedaron al zarpar
 * del embarcadero anterior) menos las ya registradas en desembarques de esta parada.
 */
/** Niños en brazos que venían al llegar a la parada, menos los ya registrados en desembarques de ella. */
const enBrazosDisponibles = (op: OperacionResponse, parada: Embarcaderos) => {
  const tramos = op.ocupacion ?? []
  const i = tramos.findIndex((t) => t.embarcadero === parada)
  if (i < 1) return 0
  const yaBajaron = (op.desembarques ?? []).filter((d) => d.embarcadero === parada).reduce((s, d) => s + (d.enBrazos ?? 0), 0)
  return Math.max(0, tramos[i - 1].enBrazosAlZarpar - yaBajaron)
}

const bicicletasDisponibles = (op: OperacionResponse, parada: Embarcaderos) => {
  const tramos = op.ocupacion ?? []
  const i = tramos.findIndex((t) => t.embarcadero === parada)
  if (i < 1) return 0
  return Math.max(0, tramos[i - 1].bicicletasAlZarpar - tramos[i].bicicletasBajan)
}

function useActualizarOperacion(op: OperacionResponse) {
  const queryClient = useQueryClient()
  return (r: OperacionResponse) => {
    queryClient.setQueryData(['operacion', op.id], r)
    queryClient.invalidateQueries({ queryKey: ['operaciones'] })
  }
}

/** Contador táctil grande (pensado para el teléfono del taquillero). */
function ContadorGrande({ valor, onCambio, maximo, etiqueta }: { valor: number; onCambio: (v: number) => void; maximo: number; etiqueta: string }) {
  const fijar = (v: number) => onCambio(Math.min(maximo, Math.max(0, Math.floor(v) || 0)))
  return (
    <div className="flex items-center justify-between gap-3 rounded-[16px] bg-fondo p-2.5">
      <button type="button" aria-label={`Restar en ${etiqueta}`} disabled={valor === 0} onClick={() => fijar(valor - 1)}
        className="size-14 flex-none rounded-[14px] border border-borde bg-white text-noche flex items-center justify-center cursor-pointer disabled:opacity-40 active:scale-95 transition-transform">
        <Minus className="size-6" />
      </button>
      <input aria-label={etiqueta} type="number" inputMode="numeric" min={0} max={maximo} value={valor}
        onFocus={(e) => e.target.select()} onChange={(e) => fijar(Number(e.target.value))}
        className="min-w-0 flex-1 text-center font-titulo text-[40px] leading-none text-noche bg-transparent border-0 outline-none [appearance:textfield]" />
      <button type="button" aria-label={`Sumar en ${etiqueta}`} disabled={valor >= maximo} onClick={() => fijar(valor + 1)}
        className="size-14 flex-none rounded-[14px] bg-azul text-white flex items-center justify-center cursor-pointer disabled:opacity-40 active:scale-95 transition-transform">
        <Plus className="size-6" />
      </button>
    </div>
  )
}

/** Barra de ocupación: a bordo frente a la capacidad de la embarcación. */
export function BarraOcupacion({ aBordo, capacidad, etiqueta }: { aBordo: number; capacidad: number; etiqueta: string }) {
  const pct = capacidad ? Math.min(100, Math.round((aBordo / capacidad) * 100)) : 0
  const lleno = aBordo >= capacidad
  return (
    <div className="flex flex-col gap-1">
      <div className="flex items-baseline justify-between gap-2 text-[12.5px]">
        <span className="text-texto-2">{etiqueta}</span>
        <span><b className={cn('font-titulo text-[18px]', lleno ? 'text-error' : 'text-noche')}>{entero(aBordo)}</b><span className="text-texto-2"> / {entero(capacidad)}</span></span>
      </div>
      <div className="h-2.5 rounded-full bg-fondo overflow-hidden" role="meter" aria-valuemin={0} aria-valuemax={capacidad} aria-valuenow={aBordo} aria-label={etiqueta}>
        <div className={cn('h-full rounded-full transition-all', lleno ? 'bg-error' : pct >= 80 ? 'bg-advertencia' : 'bg-exito')} style={{ width: `${pct}%` }} />
      </div>
    </div>
  )
}

/**
 * Registro de los pasajeros que bajan en una parada intermedia. Se hace ANTES de registrar a los que
 * suben ahí, para liberar el cupo (si no, el sistema cree que la embarcación sigue llena).
 */
export function FormularioDesembarque({ op, parada, onRegistrado }: { op: OperacionResponse; parada: Embarcaderos; onRegistrado?: () => void }) {
  const { avisar } = useAvisos()
  const actualizar = useActualizarOperacion(op)
  const t = tramoDe(op, parada)
  const declarados = t && !t.bajanRegistrados ? t.bajan : 0
  const [cantidad, setCantidad] = useState(declarados)
  const [bicicletas, setBicicletas] = useState(0)
  const bicisABordo = bicicletasDisponibles(op, parada)
  const maximoBicis = Math.min(cantidad, bicisABordo)
  const conBicicleta = Math.min(bicicletas, maximoBicis)
  // Cada niño en brazos baja cargado por otro de los que bajan
  const [brazos, setBrazos] = useState(0)
  const brazosABordo = enBrazosDisponibles(op, parada)
  const maximoBrazos = Math.min(Math.floor(cantidad / 2), brazosABordo)
  const enBrazos = Math.min(brazos, maximoBrazos)
  const m = useMutation({
    mutationFn: () => viajesService.desembarcar(op.id, { embarcadero: parada, cantidad, conBicicleta, enBrazos }),
    onSuccess: (r) => {
      actualizar(r)
      avisar(`Desembarque registrado: ${entero(cantidad)} pasajero(s)${conBicicleta ? `, ${entero(conBicicleta)} con bicicleta,` : ''} en ${t?.descripcion ?? ''}.`, 'exito')
      setCantidad(0)
      setBicicletas(0)
      setBrazos(0)
      onRegistrado?.()
    },
  })
  if (!t) return null
  const maximo = maximoDesembarque(t)
  const quedan = t.aBordoAlLlegar - (t.bajanRegistrados ? t.bajan : 0) - cantidad
  return (
    <div className="flex flex-col gap-3">
      <div className="grid grid-cols-2 gap-2 text-center">
        <div className="rounded-[12px] bg-fondo px-2 py-2.5">
          <div className="text-[11.5px] text-texto-2">Venían a bordo</div>
          <div className="font-titulo text-[24px] text-noche">{entero(t.aBordoAlLlegar)}</div>
        </div>
        <div className="rounded-[12px] bg-fondo px-2 py-2.5">
          <div className="text-[11.5px] text-texto-2">{t.bajanRegistrados ? 'Ya registrados' : 'Declarados al abordar'}</div>
          <div className="font-titulo text-[24px] text-noche">{entero(t.bajan)}</div>
        </div>
      </div>
      <span className="etiqueta">¿Cuántos bajaron en {t.descripcion}?</span>
      <ContadorGrande etiqueta={`Pasajeros que bajan en ${t.descripcion}`} valor={cantidad} onCambio={setCantidad} maximo={maximo} />
      {!t.bajanRegistrados && declarados > 0 && cantidad !== declarados && (
        <button type="button" onClick={() => setCantidad(Math.min(declarados, maximo))} className="self-start text-[13px] font-bold text-azul cursor-pointer bg-transparent border-0 p-0 underline">
          Usar los declarados ({entero(declarados)})
        </button>
      )}
      {bicisABordo > 0 && cantidad > 0 && (
        <>
          <span className="etiqueta flex items-center gap-1.5"><Bike className="size-4 text-azul" aria-hidden />¿Cuántos bajaron con bicicleta?</span>
          <ContadorGrande etiqueta={`Con bicicleta en ${t.descripcion}`} valor={conBicicleta} onCambio={setBicicletas} maximo={maximoBicis} />
          <p className="m-0 text-[12.5px] text-texto-2">Vienen {entero(bicisABordo)} bicicleta(s) en el apoya bicicletas. Registrarlas libera puestos para las que suben aquí.</p>
        </>
      )}
      {brazosABordo > 0 && cantidad > 1 && (
        <>
          <span className="etiqueta">¿Cuántos de ellos son niños en brazos?</span>
          <ContadorGrande etiqueta={`Niños en brazos que bajan en ${t.descripcion}`} valor={enBrazos} onCambio={setBrazos} maximo={maximoBrazos} />
          <p className="m-0 text-[12.5px] text-texto-2">Vienen {entero(brazosABordo)} niño(s) en brazos. No ocupan puesto, así que no liberan cupo.</p>
        </>
      )}
      {maximo === 0 && <Alerta tono="aviso">No hay pasajeros a bordo para desembarcar en esta parada.</Alerta>}
      {cantidad > 0 && <p className="m-0 text-[13px] text-texto-2">Seguirán a bordo <b className="text-negro">{entero(Math.max(0, quedan))}</b> antes de que suban los de esta parada.</p>}
      <ErrorFormulario error={m.error} />
      <Boton variante="institucional" className="w-full" icono={<ArrowDownToLine className="size-4" />} disabled={cantidad < 1 || cantidad > maximo} cargando={m.isPending} onClick={() => m.mutate()}>
        Registrar desembarque
      </Boton>
    </div>
  )
}

/** Desembarques ya registrados en el viaje; se pueden eliminar mientras está en curso. */
export function ListaDesembarques({ op, parada }: { op: OperacionResponse; parada?: Embarcaderos }) {
  const { avisar } = useAvisos()
  const actualizar = useActualizarOperacion(op)
  const puede = usePermiso('viajes.desembarcar') && op.estado === 'EN_CURSO'
  const eliminar = useMutation({
    mutationFn: (id: string) => viajesService.eliminarDesembarque(op.id, id),
    onSuccess: (r) => { actualizar(r); avisar('Desembarque eliminado.') },
    onError: (e) => avisar(e.message, 'error'),
  })
  const lista = (op.desembarques ?? []).filter((d) => !parada || d.embarcadero === parada)
  if (!lista.length) return null
  return (
    <ul className="m-0 p-0 list-none flex flex-col gap-1.5">
      {lista.map((d) => (
        <li key={d.id} className="flex items-center gap-2.5 rounded-[12px] bg-fondo px-3 py-2 text-[13px]">
          <ArrowDownToLine className="size-4 text-azul flex-none" aria-hidden />
          <span className="flex-1 min-w-0">
            <b>{entero(d.cantidad)}</b> bajaron en {d.embarcaderoDescripcion}
            {d.conBicicleta > 0 && <span className="inline-flex items-center gap-1 ml-1.5 text-azul"><Bike className="size-3.5" aria-hidden />{entero(d.conBicicleta)}</span>}
            {d.enBrazos > 0 && <span className="ml-1.5 text-texto-2">· {entero(d.enBrazos)} en brazos</span>}
            <span className="block text-[12px] text-texto-2 truncate">{hora(d.fechaHora)}{d.registradoPor && ` · ${d.registradoPor}`}</span>
          </span>
          {puede && (
            <button type="button" aria-label="Eliminar desembarque" disabled={eliminar.isPending}
              onClick={() => { if (window.confirm(`¿Eliminar el desembarque de ${d.cantidad} pasajero(s)?`)) eliminar.mutate(d.id) }}
              className="size-10 flex-none rounded-[10px] text-texto-2 hover:text-error hover:bg-error-suave flex items-center justify-center cursor-pointer">
              <Trash2 className="size-4" />
            </button>
          )}
        </li>
      ))}
    </ul>
  )
}

/**
 * Paso «¿Bajó alguien aquí?» dentro del registro de taquilla, cuando el abordaje es una parada
 * intermedia del viaje.
 */
export function PasoDesembarque({ op, parada }: { op: OperacionResponse; parada: Embarcaderos }) {
  const puede = usePermiso('viajes.desembarcar')
  const t = tramoDe(op, parada)
  if (!t?.paradaIntermedia || op.estado !== 'EN_CURSO' || !puede) return null
  const cupo = Math.max(0, op.capacidadPasajeros - t.puestosAlZarpar)
  const llego = paradaRegistrada(op, parada)
  return (
    <Tarjeta>
      <EncabezadoTarjeta titulo="1 · Desembarque en esta parada" icono={<ArrowDownToLine />}
        subtitulo="Registre primero cuántos bajaron: así se libera el cupo para los que suben." />
      {llego ? (
        <FormularioDesembarque key={`${op.id}-${parada}-${t.bajanRegistrados}`} op={op} parada={parada} />
      ) : (
        <AvisoParadaPendiente descripcion={t.descripcion} />
      )}
      <ListaDesembarques op={op} parada={parada} />
      <BarraOcupacion aBordo={t.puestosAlZarpar} capacidad={op.capacidadPasajeros} etiqueta={`Puestos ocupados al zarpar · cupo para ${entero(cupo)} más`} />
      <BarraOcupacion aBordo={t.bicicletasAlZarpar} capacidad={op.capacidadBicicletas}
        etiqueta={`Bicicletas · ${entero(Math.max(0, op.capacidadBicicletas - t.bicicletasAlZarpar))} puesto(s) libre(s)`} />
    </Tarjeta>
  )
}

/** Ocupación del viaje por embarcadero: cuántos suben, cuántos bajan y cuántos van a bordo. */
export function OcupacionViaje({ op, onDesembarcar }: { op: OperacionResponse; onDesembarcar?: () => void }) {
  const tramos = op.ocupacion ?? []
  if (!tramos.length) return null
  const maximo = Math.max(0, ...tramos.map((t) => t.puestosAlZarpar))
  return (
    <Tarjeta>
      <EncabezadoTarjeta titulo="Ocupación por tramo" icono={<UsersRound />}
        subtitulo={`Capacidad ${entero(op.capacidadPasajeros)} puestos · máximo ocupado ${entero(maximo)} · apoya bicicletas ${entero(op.capacidadBicicletas)}`}
        acciones={onDesembarcar && <Boton variante="suave" pequeno icono={<ArrowDownToLine className="size-3.5" />} onClick={onDesembarcar}>Desembarcar</Boton>} />
      <ol className="m-0 p-0 list-none flex flex-col gap-3">
        {tramos.map((t, i) => {
          const ultimo = i === tramos.length - 1
          return (
            <li key={t.embarcadero} className="rounded-[14px] border border-borde p-3 flex flex-col gap-2">
              <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1">
                <b className="text-[14px]">{t.descripcion}</b>
                <span className="flex items-center gap-3 text-[12.5px] text-texto-2">
                  {i > 0 && (
                    <span className="inline-flex items-center gap-1" title={t.bajanRegistrados || ultimo ? 'Registrados' : 'Declarados al abordar'}>
                      <ArrowDownToLine className="size-3.5" aria-hidden />bajan <b className="text-negro">{entero(t.bajan)}</b>
                      {t.paradaIntermedia && !t.bajanRegistrados && <span className="text-[11px]">(declarados)</span>}
                    </span>
                  )}
                  {!ultimo && <span className="inline-flex items-center gap-1"><ArrowUpFromLine className="size-3.5" aria-hidden />suben <b className="text-negro">{entero(t.suben)}</b></span>}
                  {(t.bicicletasSuben > 0 || t.bicicletasBajan > 0) && (
                    <span className="inline-flex items-center gap-1" title="Bicicletas que suben / bajan">
                      <Bike className="size-3.5" aria-hidden />
                      {t.bicicletasSuben > 0 && <>+<b className="text-negro">{entero(t.bicicletasSuben)}</b></>}
                      {t.bicicletasBajan > 0 && <> −<b className="text-negro">{entero(t.bicicletasBajan)}</b></>}
                    </span>
                  )}
                </span>
              </div>
              {!ultimo && <BarraOcupacion aBordo={t.puestosAlZarpar} capacidad={op.capacidadPasajeros}
                etiqueta={`Puestos al zarpar${t.enBrazosAlZarpar ? ` · ${t.enBrazosAlZarpar} niño(s) en brazos` : ''}`} />}
              {!ultimo && t.bicicletasAlZarpar > 0 && <BarraOcupacion aBordo={t.bicicletasAlZarpar} capacidad={op.capacidadBicicletas} etiqueta="Bicicletas al zarpar" />}
            </li>
          )
        })}
      </ol>
      <ListaDesembarques op={op} />
    </Tarjeta>
  )
}

/** La embarcación aún no llega a la parada: el desembarque se habilita cuando el operador la registre. */
export function AvisoParadaPendiente({ descripcion }: { descripcion: string }) {
  return (
    <Alerta tono="aviso" titulo={`Esperando la llegada a ${descripcion}`}>
      El desembarque se habilita cuando el operador registre la parada. Esta pantalla se actualiza sola.
    </Alerta>
  )
}

/**
 * Modal de desembarque desde la bitácora. Solo se elige parada si hay varias; las que aún no tienen la
 * llegada registrada aparecen bloqueadas.
 */
export function DialogoDesembarque({ op, abierto, onCerrar }: { op: OperacionResponse; abierto: boolean; onCerrar: () => void }) {
  const paradas = paradasIntermedias(op)
  const listas = paradas.filter((p) => paradaRegistrada(op, p.embarcadero))
  const [elegida, setParada] = useState<Embarcaderos | ''>('')
  // Con una sola parada disponible no hay nada que elegir
  const parada = elegida || (listas.length === 1 ? listas[0].embarcadero : '')
  if (!abierto) return null
  const t = parada ? tramoDe(op, parada) : undefined
  return (
    <Modal abierto onCerrar={onCerrar} ancho="sm" titulo={t ? `Desembarque en ${t.descripcion}` : 'Registrar desembarque'}
      subtitulo={`Viaje ${op.codigo} · pasajeros que bajan en una parada intermedia`}>
      {!paradas.length ? (
        <Alerta tono="info">Este recorrido no tiene paradas intermedias: en el destino final bajan todos.</Alerta>
      ) : !listas.length ? (
        <AvisoParadaPendiente descripcion={paradas.map((p) => p.descripcion).join(' / ')} />
      ) : (
        <>
          {paradas.length > 1 && (
            <div className="grid grid-cols-1 gap-2">
              {paradas.map((p) => {
                const llego = paradaRegistrada(op, p.embarcadero)
                return (
                  <button key={p.embarcadero} type="button" disabled={!llego} onClick={() => setParada(p.embarcadero)}
                    className={cn('rounded-[12px] border px-3.5 py-3 text-left text-[14px] font-bold cursor-pointer disabled:cursor-not-allowed disabled:opacity-50',
                      parada === p.embarcadero ? 'border-azul bg-azul-suave text-azul' : 'border-borde bg-white')}>
                    {p.descripcion}
                    {!llego && <span className="block text-[12px] font-normal text-texto-2">Llegada pendiente de registro</span>}
                  </button>
                )
              })}
            </div>
          )}
          {parada && (
            <>
              <FormularioDesembarque key={parada} op={op} parada={parada} onRegistrado={onCerrar} />
              <ListaDesembarques op={op} parada={parada} />
            </>
          )}
        </>
      )}
    </Modal>
  )
}
