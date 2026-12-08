# Comunicaciones al supervisor del contrato

Este documento explica cómo BUSINÚ comunica fallas y novedades al supervisor del contrato
(§7.1.12, R50 y numeral 4.4 del anexo): cuándo se comunica, cuándo no, quién puede hacerlo y qué
contiene el correo.

---

## 1. Idea general

- **Un solo canal:** correo electrónico al supervisor del contrato.
- **Un solo destinatario:** la variable `CORREO_SUPERVISOR` configurada en el servidor. Quien
  reporta **no** elige ni escribe el destinatario, así que no se puede enviar a la persona equivocada.
- **Siempre queda constancia:** cada intento se guarda en `comunicaciones_falla` con estado
  `PENDIENTE` → `ENVIADO` (con Message-ID y fecha) o `FALLIDO` (con la causa). Un envío fallido se
  puede **reintentar** desde la misma pantalla.
- **El correo se arma solo** con los datos del registro. La persona no tiene que redactar nada:
  puede cambiar el asunto y agregar una nota opcional, que va al inicio del correo.

> **Importante:** BUSINÚ **no envía correos automáticamente** según la severidad o la criticidad.
> Siempre los envía una persona, con el botón **Comunicar** o con el interruptor **«¿Afecta la
> continuidad del servicio?»** al registrar una novedad. La severidad sirve para tres cosas:
> 1. mostrar la recomendación de comunicar;
> 2. resaltar las alertas en el panel;
> 3. aparecer en el asunto del correo.
>
> La única regla obligatoria es la de infraestructura con intervención externa (ver 3.1).

---

## 2. Qué se puede comunicar y qué contiene el correo

| Tipo de registro | Dónde se comunica | Quién puede | Qué incluye el correo (generado por el servidor) |
|---|---|---|---|
| **Novedad de infraestructura** (embarcadero o ayuda a la navegación) | Detalle del registro → «Comunicar al supervisor» | Cualquier rol que registre novedades (supervisor, operador, taquillero) | Lugar, componente, tipo de registro, estado observado, severidad, aspectos afectados, descripción, acciones realizadas, entidad competente y número de evidencias |
| **Novedad del viaje** (mecánica, operacional, climática) | 1) Al registrarla en «Registrar novedad», activando «¿Afecta la continuidad del servicio?»<br>2) Desde la bitácora del viaje → tarjeta «Comunicaciones al supervisor» → **Comunicar** | Supervisor y operador de embarcación | Número del viaje, embarcación, recorrido, horas, estado del viaje y de la nave, clima y nivel del río, tripulación, pasajeros, **verificación previa** (con los puntos no conformes y la justificación), **condiciones mecánicas** (con severidad y detalle), **novedades de la bitácora** y **suspensión** (causa, detalle y autoridad) si la hubo |
| **Suspensión de la embarcación** | Hoja de vida → pestaña «Suspensiones» → **Comunicar** (mientras esté vigente) | Supervisor y operador de embarcación | Embarcación, causa, detalle, autoridad, desde cuándo y si sigue vigente o ya se levantó |
| **Mantenimiento** | *(El servidor ya lo soporta; todavía no hay botón en la pantalla de mantenimiento)* | Supervisor y operador de embarcación | Tipo, sistema y motor, fecha, actividades, novedades encontradas, recomendaciones y próxima intervención |

El **asunto** también se genera solo y resume la gravedad. Por ejemplo:

```
[BUSINÚ] Novedad en el viaje (Alta) – B-0812-0630 – Betanci – Rancho Grande → Centro Verde
[BUSINÚ] Viaje suspendido – Y-0812-1536 – Yapel – …
[BUSINÚ] Novedad ALTA – Embarcadero Centro Calle 22 – Muelle
[BUSINÚ] Embarcación Betanci fuera de servicio – Condiciones climáticas …
```

En el viaje, el asunto toma la **mayor severidad** entre las condiciones mecánicas registradas.

---

## 3. Cuándo se comunica y cuándo no

### 3.1 Infraestructura (embarcaderos y ayudas a la navegación)

| Situación | ¿Hay que comunicar? | Qué hace el sistema |
|---|---|---|
| El registro **requiere intervención de otra entidad** (Alcaldía, Armada, CVS, etc.) | **Sí, es obligatorio** | El registro queda como «pendiente de comunicar» y aparece en alertas con las horas que lleva sin comunicar. **No se puede cerrar** hasta que el correo quede `ENVIADO`; recién ahí pasa a `COMUNICADO`. |
| Estado `FUERA_DE_SERVICIO` o severidad `ALTA` / `CRÍTICA`, sin intervención externa | **Recomendado** | El formulario muestra el aviso «Si la condición afecta la navegación segura, comuníquela al supervisor». No es obligatorio y no bloquea nada. |
| Severidad `BAJA` / `MEDIA`, lo resuelve el propio operador | **No hace falta** | Queda registrado y se puede cerrar directamente (solo el supervisor cierra). |
| Registro ya `CERRADO` | **No se puede** | El servidor rechaza la comunicación: «El registro ya está cerrado; no se comunica». |

### 3.2 Novedades del viaje (bitácora)

| Situación | ¿Hay que comunicar? | Qué hace el sistema |
|---|---|---|
| La novedad **afecta la continuidad del servicio** (retrasos, suspensión, falla que impide seguir) | **Sí** | Al registrarla se activa el interruptor «¿Afecta la continuidad del servicio?»: se guarda en la bitácora y se envía el correo con **toda** la bitácora del viaje, destacando al inicio la novedad recién registrada. |
| El viaje se **suspende** | **Sí (recomendado)** | Desde la bitácora → **Comunicar**. El correo incluye la causa, el detalle y la autoridad de la suspensión. |
| Condición mecánica `ALTA` / `CRÍTICA` | **Recomendado** | La severidad aparece en el asunto. La decisión es del operador o del supervisor. |
| Novedad menor que no afecta el servicio | **No hace falta** | Queda en la bitácora y en la hoja de vida de la embarcación («Zarpes con novedades»). |
| El taquillero | **No comunica novedades de viaje** | El servidor responde 403. Las novedades de viaje las comunica la tripulación o el supervisor. |

### 3.3 Suspensión de la embarcación

| Situación | ¿Hay que comunicar? |
|---|---|
| La embarcación queda **fuera de servicio** (suspensión vigente) | **Sí**: el supervisor del contrato debe saber que esa embarcación no presta servicio. Se comunica desde la pestaña «Suspensiones» mientras esté vigente. |
| La suspensión ya se **levantó** | No aparece el botón; el historial de correos enviados sigue visible. |

### 3.4 Cuando no se puede comunicar

- **No hay `CORREO_SUPERVISOR` configurado:** se muestra «No hay correo del supervisor configurado»
  y el botón de envío queda deshabilitado.
- **El servidor de correo falla:** queda constancia `FALLIDO` con la causa. En la novedad de
  infraestructura **no** cambia a `COMUNICADO`. Se reintenta con **Reintentar envío**.

---

## 4. Qué se cambió y por qué aporta al negocio

| Antes | Ahora | Aporte |
|---|---|---|
| Había dos mecanismos: un formulario manual de «comunicar al supervisor» en infraestructura (escribir a quién y qué) y el correo. | Un solo mecanismo: el correo al supervisor configurado, con constancia de cada intento. | Una sola fuente de verdad. «Comunicado» significa que el correo **salió de verdad**, no que alguien marcó una casilla. |
| En viajes y suspensiones se abría un recuadro vacío para escribir asunto y mensaje a mano. | El servidor arma el correo con los datos del registro. Se puede **ver el correo antes de enviarlo** y agregar una nota opcional. | No hay que redactar ni copiar datos, y los correos son completos y uniformes: el supervisor entiende la novedad sin entrar al sistema. |
| Las novedades del viaje solo vivían en la bitácora. | Además aparecen en la **hoja de vida** de la embarcación: pestaña «Bitácora de zarpes» (totales, zarpes con novedades) y tarjeta «Novedades mecánicas» del resumen. También van en el PDF. | Historial técnico completo de la embarcación (§4.3): mantenimientos **y** lo observado en cada zarpe. |
| Cualquier destinatario. | Destinatario fijo `CORREO_SUPERVISOR`. | No se puede enviar a la persona equivocada. |
| Un registro de infraestructura con intervención externa se podía cerrar sin avisar. | No se puede cerrar hasta que el correo quede `ENVIADO`. | Se cumple el numeral 4.4: lo que no le corresponde al operador queda comunicado. |
| Un fallo del correo no dejaba rastro. | Constancia `FALLIDO` con la causa y botón para reintentar. | Trazabilidad ante interventoría y auditoría. |

---

## 5. Referencia técnica

- `POST /comunicaciones` con cuerpo `{ referenciaTipo, referenciaId, asunto?, mensaje? }`: `asunto`
  reemplaza el generado y `mensaje` es la nota adicional.
- `GET /comunicaciones/vista-previa?referenciaTipo=&referenciaId=`: asunto y cuerpo que se enviarán.
- `POST /comunicaciones/{id}/reintentar`: reintenta un envío `FALLIDO`.
- `GET /comunicaciones?referenciaTipo=&referenciaId=`: historial de envíos del registro.
- `GET /comunicaciones/destinatario`: correo configurado (204 si no hay).
- Permisos (`ComunicacionServicio.exigirPermiso`):
  - `INFRAESTRUCTURA`: cualquier rol.
  - `OPERACION`, `SUSPENSION` y `MANTENIMIENTO`: supervisor y operador de embarcación.
