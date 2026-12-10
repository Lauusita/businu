import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { ChevronDown, Mail, RefreshCw, Send } from 'lucide-react'
import { Cargando, ErrorCarga, ErrorFormulario } from '../../components/feedback/Estados'
import { useAvisos } from '../../components/feedback/avisos-context'
import { Alerta } from '../../components/ui/Alerta'
import { Boton } from '../../components/ui/Boton'
import { AreaTexto, Campo, Entrada } from '../../components/ui/Campo'
import { Insignia } from '../../components/ui/Insignia'
import { Modal } from '../../components/ui/Modal'
import { EncabezadoTarjeta, Tarjeta } from '../../components/ui/Tarjeta'
import { comunicacionesService } from '../../services/modules/comunicaciones.service'
import type { ComunicacionResponse } from '../../types/api'
import { ESTADO_ENVIO, type TipoReferenciaFalla } from '../../types/enums'
import { fechaHora } from '../../utils/formato'
import { useDestinatario, usePuedeComunicar } from './comunicaciones-hooks'

/**
 * Único flujo para comunicar fallas y novedades al supervisor del contrato (R50, §4.4).
 * El destinatario no se elige: siempre es el correo configurado en el servidor (CORREO_SUPERVISOR).
 * Solo cuando el correo queda ENVIADO la novedad cuenta como comunicada.
 */

const claveLista = (tipo: TipoReferenciaFalla, id: string) => ['comunicaciones', tipo, id]

/** Qué datos del registro arma el servidor en el correo, según el tipo. */
const CONTENIDO: Record<TipoReferenciaFalla, string> = {
  OPERACION: 'los datos del viaje, la verificación previa, las condiciones mecánicas, las novedades de la bitácora y la suspensión (si la hubo)',
  SUSPENSION: 'la embarcación, la causa, el detalle, la autoridad y desde cuándo está fuera de servicio',
  MANTENIMIENTO: 'el tipo de mantenimiento, el sistema intervenido, las actividades, las novedades encontradas y las recomendaciones',
  INFRAESTRUCTURA: 'el lugar, el componente, el estado, la severidad, la descripción y las acciones realizadas',
}

/**
 * Formulario de comunicación (para usarlo dentro de un modal o en línea). Si el envío falla, se queda
 * abierto mostrando la causa y permite reintentar; si queda ENVIADO llama a onEnviado.
 */
export function FormularioComunicar({ referenciaTipo, referenciaId, onEnviado, onCancelar, enLinea }: {
  referenciaTipo: TipoReferenciaFalla
  referenciaId: string
  onEnviado: (c: ComunicacionResponse) => void
  onCancelar: () => void
  enLinea?: boolean
}) {
  const queryClient = useQueryClient()
  const destinatario = useDestinatario()
  const infra = referenciaTipo === 'INFRAESTRUCTURA'
  // El servidor arma el correo a partir del registro; aquí se muestra tal cual antes de enviarlo
  const vista = useQuery({
    queryKey: ['comunicaciones', 'vista-previa', referenciaTipo, referenciaId],
    queryFn: () => comunicacionesService.vistaPrevia(referenciaTipo, referenciaId),
    staleTime: 0,
  })
  const [verCorreo, setVerCorreo] = useState(false)
  const [asunto, setAsunto] = useState('')
  const [mensaje, setMensaje] = useState('')
  const [fallida, setFallida] = useState<ComunicacionResponse | null>(null)

  const terminar = (c: ComunicacionResponse) => {
    queryClient.invalidateQueries({ queryKey: claveLista(referenciaTipo, referenciaId) })
    if (infra) queryClient.invalidateQueries({ queryKey: ['infraestructura'] })
    if (c.estado === 'ENVIADO') onEnviado(c)
    else setFallida(c)
  }
  const enviar = useMutation({
    mutationFn: () => comunicacionesService.registrar({
      referenciaTipo, referenciaId,
      asunto: asunto.trim() || undefined,
      mensaje: mensaje.trim() || undefined,
    }),
    onSuccess: terminar,
  })
  const reintentar = useMutation({ mutationFn: (id: string) => comunicacionesService.reintentar(id), onSuccess: terminar })

  const sinDestinatario = destinatario.isSuccess && !destinatario.data?.destinatario
  const ocupado = enviar.isPending || reintentar.isPending

  const botones = (
    <>
      <Boton variante="fantasma" onClick={onCancelar} disabled={ocupado}>{fallida ? 'Cerrar' : 'Cancelar'}</Boton>
      {fallida ? (
        <Boton variante="institucional" icono={<RefreshCw className="size-4" />} cargando={reintentar.isPending} onClick={() => reintentar.mutate(fallida.id)}>
          Reintentar envío
        </Boton>
      ) : (
        <Boton variante="institucional" icono={<Send className="size-4" />} cargando={enviar.isPending} disabled={sinDestinatario}
          onClick={() => enviar.mutate()}>
          Enviar correo
        </Boton>
      )}
    </>
  )

  return (
    <div className="flex flex-col gap-3">
      <div className="rounded-[12px] bg-fondo px-3.5 py-3 text-[13px] flex items-start gap-2.5">
        <Mail className="size-4 mt-0.5 flex-none text-azul" aria-hidden />
        <div className="min-w-0">
          <span className="text-texto-2">Para: </span>
          {destinatario.isLoading ? '…' : <b className="break-all">{destinatario.data?.destinatario ?? 'sin configurar'}</b>}
          <div className="text-[12px] text-texto-2">Supervisor del contrato</div>
        </div>
      </div>
      {sinDestinatario && (
        <Alerta tono="error" titulo="No hay correo del supervisor configurado">
          Solicite al administrador configurar CORREO_SUPERVISOR en el servidor.
        </Alerta>
      )}
      {!fallida && (
        <>
          <p className="m-0 text-[13px] text-texto-2">
            No tiene que redactar nada: el correo se arma solo con {CONTENIDO[referenciaTipo]}.
            {infra && <> La novedad queda como <b>comunicada</b> solo si el correo se envía.</>}
          </p>
          <div className="rounded-[12px] border border-borde">
            <button type="button" onClick={() => setVerCorreo((v) => !v)} aria-expanded={verCorreo}
              className="w-full flex items-center justify-between gap-2 px-3.5 py-3 text-left text-[13px] font-bold text-azul bg-transparent border-0 cursor-pointer">
              <span className="min-w-0 truncate">{vista.data ? vista.data.asunto : 'Correo que se enviará'}</span>
              <ChevronDown className={`size-4 flex-none transition-transform ${verCorreo ? 'rotate-180' : ''}`} aria-hidden />
            </button>
            {verCorreo && (
              <div className="border-t border-borde px-3.5 py-3">
                {vista.isLoading ? <Cargando alto={60} /> : vista.error ? <ErrorCarga error={vista.error} /> : (
                  <pre className="m-0 max-h-[300px] overflow-auto whitespace-pre-wrap break-words font-[inherit] text-[12.5px] text-negro">{vista.data?.mensaje}</pre>
                )}
              </div>
            )}
          </div>
          <Campo etiqueta="Asunto" opcional ayuda="Si lo deja vacío se usa el asunto generado">
            {(p) => <Entrada {...p} maxLength={200} value={asunto} placeholder={vista.data?.asunto} onChange={(e) => setAsunto(e.target.value)} />}
          </Campo>
          <Campo etiqueta="Nota adicional" opcional ayuda="Va al inicio del correo, antes de los datos del registro">
            {(p) => <AreaTexto {...p} maxLength={4000} rows={3} value={mensaje} onChange={(e) => setMensaje(e.target.value)}
              placeholder="Por ejemplo: qué necesita del supervisor o qué medidas ya se tomaron" />}
          </Campo>
        </>
      )}
      {fallida && (
        <Alerta tono="error" titulo="El correo no se pudo enviar">
          {fallida.error ?? 'Error del servidor de correo.'} Quedó constancia del intento; puede reintentarlo ahora o más tarde.
        </Alerta>
      )}
      <ErrorFormulario error={enviar.error ?? reintentar.error} />
      {enLinea && <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 [&>button]:w-full sm:[&>button]:w-auto">{botones}</div>}
      {!enLinea && <PieFormulario>{botones}</PieFormulario>}
    </div>
  )
}

/** Botones al final del formulario cuando va dentro del cuerpo de un modal. */
function PieFormulario({ children }: { children: ReactNode }) {
  return <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 pt-1 [&>button]:w-full sm:[&>button]:w-auto">{children}</div>
}

/** Modal de comunicación: se cierra solo cuando el correo queda enviado. */
export function DialogoComunicar({ referenciaTipo, referenciaId, abierto, onCerrar, onEnviado }: {
  referenciaTipo: TipoReferenciaFalla
  referenciaId: string
  abierto: boolean
  onCerrar: () => void
  onEnviado?: (c: ComunicacionResponse) => void
}) {
  const { avisar } = useAvisos()
  if (!abierto) return null
  return (
    <Modal abierto onCerrar={onCerrar} titulo="Comunicar al supervisor del contrato" subtitulo="Se envía por correo y queda constancia del envío (§7.1.12).">
      <FormularioComunicar referenciaTipo={referenciaTipo} referenciaId={referenciaId}
        onCancelar={onCerrar}
        onEnviado={(c) => { avisar('Correo enviado al supervisor del contrato.', 'exito'); onEnviado?.(c); onCerrar() }} />
    </Modal>
  )
}

/** Lista de comunicaciones de un registro, con reintento de las fallidas. */
export function ListaComunicaciones({ referenciaTipo, referenciaId, vacio = 'Aún no se ha comunicado este registro.' }: {
  referenciaTipo: TipoReferenciaFalla; referenciaId: string; vacio?: string | null
}) {
  const queryClient = useQueryClient()
  const { avisar } = useAvisos()
  const q = useQuery({
    queryKey: claveLista(referenciaTipo, referenciaId),
    queryFn: () => comunicacionesService.listar(referenciaTipo, referenciaId),
  })
  const reintentar = useMutation({
    mutationFn: comunicacionesService.reintentar,
    onSuccess: (r) => {
      queryClient.invalidateQueries({ queryKey: claveLista(referenciaTipo, referenciaId) })
      if (referenciaTipo === 'INFRAESTRUCTURA') queryClient.invalidateQueries({ queryKey: ['infraestructura'] })
      avisar(r.estado === 'ENVIADO' ? 'Correo enviado.' : `No se pudo enviar: ${r.error ?? 'error del servidor de correo'}`, r.estado === 'ENVIADO' ? 'exito' : 'error')
    },
    onError: (e) => avisar(e.message, 'error'),
  })
  if (q.isLoading) return <Cargando alto={60} />
  if (q.error) return <ErrorCarga error={q.error} />
  if (!q.data?.length) return vacio ? <p className="m-0 text-[13px] text-texto-2">{vacio}</p> : null
  return (
    <ul className="m-0 p-0 list-none flex flex-col gap-2">
      {q.data.map((c) => (
        <li key={c.id} className="rounded-[12px] bg-fondo px-3 py-2.5 text-[13px]">
          <div className="flex items-start justify-between gap-2">
            <b className="min-w-0 break-words">{c.asunto}</b>
            <Insignia tono={c.estado === 'ENVIADO' ? 'ok' : c.estado === 'FALLIDO' ? 'err' : 'warn'}>{ESTADO_ENVIO[c.estado]}</Insignia>
          </div>
          <div className="text-[12px] text-texto-2 mt-0.5 break-words">
            Para {c.destinatario} · {fechaHora(c.fechaEnvio ?? c.fechaRegistro)} · {c.intentos} intento(s){c.registradoPor && ` · ${c.registradoPor}`}
          </div>
          {c.error && c.estado !== 'ENVIADO' && <div className="text-[12px] text-error mt-0.5 break-words">{c.error}</div>}
          {c.estado === 'FALLIDO' && (
            <Boton variante="secundario" pequeno className="mt-2" icono={<RefreshCw className="size-3.5" />} cargando={reintentar.isPending && reintentar.variables === c.id} onClick={() => reintentar.mutate(c.id)}>
              Reintentar envío
            </Boton>
          )}
        </li>
      ))}
    </ul>
  )
}

/** Tarjeta de comunicaciones de un registro (viaje, suspensión, mantenimiento…), con botón para comunicar. */
export function Comunicaciones({ referenciaTipo, referenciaId }: { referenciaTipo: TipoReferenciaFalla; referenciaId: string }) {
  const permitido = usePuedeComunicar(referenciaTipo)
  const [abierto, setAbierto] = useState(false)
  if (!permitido) return null
  return (
    <Tarjeta>
      <EncabezadoTarjeta titulo="Comunicaciones al supervisor" icono={<Mail />} acciones={<Boton variante="suave" pequeno icono={<Send className="size-3.5" />} onClick={() => setAbierto(true)}>Comunicar</Boton>} />
      <ListaComunicaciones referenciaTipo={referenciaTipo} referenciaId={referenciaId} />
      <DialogoComunicar abierto={abierto} onCerrar={() => setAbierto(false)} referenciaTipo={referenciaTipo} referenciaId={referenciaId} />
    </Tarjeta>
  )
}
