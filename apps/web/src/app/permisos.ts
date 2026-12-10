import type { Rol } from '../types/enums'

/**
 * Qué módulos ve cada rol, según las anotaciones @PreAuthorize del backend.
 * El SUPERVISOR tiene acceso a todo (ver `puede`); la matriz lo incluye además por claridad.
 * Ocultar un módulo es solo una ayuda de navegación: la API sigue validando cada permiso.
 */
export type Permiso =
  | 'panel'
  | 'viajes.ver' | 'viajes.registrar' | 'viajes.desembarcar' | 'viajes.embarcar'
  | 'embarcaciones.ver' | 'embarcaciones.hojaVidaPdf' | 'embarcaciones.horometro' | 'embarcaciones.suspender'
  | 'embarcaciones.levantar'
  | 'infraestructura.ver' | 'infraestructura.comunicar' | 'infraestructura.cerrar'
  | 'usuarios.ver' | 'usuarios.registrar' | 'usuarios.caracterizacion'
  | 'personal'
  | 'combustible'
  | 'mantenimiento.registrar'
  | 'informes' | 'exportar' | 'auditoria'
  | 'pqrs'
  | 'comunicaciones'

const TODOS: Rol[] = ['SUPERVISOR', 'OPERADOR_EMBARCACION', 'TAQUILLERO']
const SUP: Rol[] = ['SUPERVISOR']
const SUP_OP: Rol[] = ['SUPERVISOR', 'OPERADOR_EMBARCACION']
const SUP_TAQ: Rol[] = ['SUPERVISOR', 'TAQUILLERO']

const MATRIZ: Record<Permiso, Rol[]> = {
  panel: TODOS,
  'viajes.ver': TODOS,
  'viajes.registrar': SUP_OP,
  'viajes.desembarcar': SUP_TAQ,
  'viajes.embarcar': SUP_TAQ,
  'embarcaciones.ver': TODOS,
  'embarcaciones.hojaVidaPdf': SUP,
  'embarcaciones.horometro': SUP,
  'embarcaciones.suspender': SUP_OP,
  'embarcaciones.levantar': SUP,        // levantar una restricción no es cerrar una alerta
  'infraestructura.ver': TODOS,
  'infraestructura.comunicar': TODOS,   // cualquiera que registre la novedad la puede comunicar
  'infraestructura.cerrar': SUP,
  'usuarios.ver': ['SUPERVISOR', 'TAQUILLERO'], // supervisor: caracterización · taquillero: registro
  'usuarios.registrar': SUP_TAQ,        // taquilla y supervisor registran pasajeros y desembarques (el operador no)
  'usuarios.caracterizacion': SUP,
  personal: SUP,
  combustible: SUP_OP,
  'mantenimiento.registrar': SUP_OP,
  informes: SUP,
  exportar: SUP,
  auditoria: SUP,
  pqrs: SUP,
  comunicaciones: SUP_OP,               // novedades de viaje, suspensión y mantenimiento
}

/** El supervisor puede todo; los demás roles, lo que diga la matriz. */
export const puede = (rol: Rol | undefined, permiso: Permiso) =>
  rol === 'SUPERVISOR' || (!!rol && MATRIZ[permiso].includes(rol))
