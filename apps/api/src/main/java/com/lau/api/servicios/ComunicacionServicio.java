package com.lau.api.servicios;

import com.lau.api.dominio.AyudaNavegacion;
import com.lau.api.dominio.ComunicacionFalla;
import com.lau.api.dominio.Mantenimiento;
import com.lau.api.dominio.NovedadMecanica;
import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.Personal;
import com.lau.api.dominio.RegistroInfraestructura;
import com.lau.api.dominio.SuspensionEmbarcacion;
import com.lau.api.dominio.VerificacionPrevia;
import com.lau.api.dominio.enums.seguimiento.Severidad;
import com.lau.api.dominio.enums.comunicacion.EstadoEnvio;
import com.lau.api.dominio.enums.comunicacion.TipoReferenciaFalla;
import com.lau.api.dominio.enums.personal.Rol;
import com.lau.api.dominio.enums.seguimiento.EntidadCompetente;
import com.lau.api.dto.comunicacion.ComunicacionRequest;
import com.lau.api.dto.comunicacion.ComunicacionResponse;
import com.lau.api.exceptions.BusinessException;
import com.lau.api.exceptions.ForbiddenException;
import com.lau.api.exceptions.NotFoundException;
import com.lau.api.repositorio.ComunicacionFallaRepositorio;
import com.lau.api.repositorio.MantenimientoRepositorio;
import com.lau.api.repositorio.OperacionRepositorio;
import com.lau.api.repositorio.PersonalRepositorio;
import com.lau.api.repositorio.RegistroInfraestructuraRepositorio;
import com.lau.api.repositorio.SuspensionEmbarcacionRepositorio;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Único mecanismo para comunicar fallas y novedades al supervisor del contrato (§7.1.12, R50, §4.4).
 *
 * <p>El destinatario es siempre el correo configurado (CORREO_SUPERVISOR); no lo elige quien reporta.
 *
 * <p>Sin transacción de método a propósito: la constancia se guarda PENDIENTE antes de intentar el
 * envío, y el resultado (ENVIADO con Message-ID, o FALLIDO con la causa) se guarda después. Así queda
 * constancia aunque el servidor de correo falle, y nunca se marca ENVIADO sin confirmación. Solo con
 * ENVIADO un registro de infraestructura pasa a COMUNICADO.
 */
@Service
public class ComunicacionServicio {

    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZONA);

    private final ComunicacionFallaRepositorio comunicaciones;
    private final PersonalRepositorio personal;
    private final OperacionRepositorio operaciones;
    private final SuspensionEmbarcacionRepositorio suspensiones;
    private final MantenimientoRepositorio mantenimientos;
    private final RegistroInfraestructuraRepositorio registrosInfra;
    private final CorreoServicio correo;
    private final TransactionTemplate tx;
    private final String correoSupervisor;

    public ComunicacionServicio(ComunicacionFallaRepositorio comunicaciones, PersonalRepositorio personal,
                                OperacionRepositorio operaciones, SuspensionEmbarcacionRepositorio suspensiones,
                                MantenimientoRepositorio mantenimientos,
                                RegistroInfraestructuraRepositorio registrosInfra, CorreoServicio correo,
                                PlatformTransactionManager txManager,
                                @Value("${businu.correo.supervisor:}") String correoSupervisor) {
        this.comunicaciones = comunicaciones;
        this.personal = personal;
        this.operaciones = operaciones;
        this.suspensiones = suspensiones;
        this.mantenimientos = mantenimientos;
        this.registrosInfra = registrosInfra;
        this.correo = correo;
        this.tx = new TransactionTemplate(txManager);
        this.correoSupervisor = correoSupervisor;
    }

    public ComunicacionResponse registrar(ComunicacionRequest r, UUID usuarioId) {
        Personal quien = buscarPersonal(usuarioId);
        exigirPermiso(quien, r.referenciaTipo());
        String destinatario = destinatario();

        // El correo se arma siempre desde el registro: quien comunica solo puede cambiar el asunto y agregar una nota
        Contenido generado = contenido(r.referenciaTipo(), r.referenciaId(), quien);
        String asunto = vacio(r.asunto()) ? generado.asunto() : r.asunto().trim();
        String mensaje = vacio(r.mensaje()) ? generado.mensaje()
                : "Nota de quien comunica:\n" + r.mensaje().trim() + "\n\n" + generado.mensaje();

        ComunicacionFalla c = comunicaciones.save(new ComunicacionFalla(r.referenciaTipo(), r.referenciaId(),
                destinatario, asunto, mensaje, quien));
        return toResponse(enviar(c, quien), quien);
    }

    /** Lo que se enviará (asunto y cuerpo generados), para mostrarlo antes de enviar. */
    public Contenido vistaPrevia(TipoReferenciaFalla tipo, UUID referenciaId, UUID usuarioId) {
        Personal quien = buscarPersonal(usuarioId);
        exigirPermiso(quien, tipo);
        return contenido(tipo, referenciaId, quien);
    }

    /** Reintenta una comunicación que falló (p. ej. cuando se configura o se recupera el servidor SMTP). */
    public ComunicacionResponse reintentar(UUID id, UUID usuarioId) {
        Personal quien = buscarPersonal(usuarioId);
        ComunicacionFalla c = comunicaciones.findById(id)
                .orElseThrow(() -> new NotFoundException("Comunicación no encontrada"));
        exigirPermiso(quien, c.getReferenciaTipo());
        return toResponse(enviar(c, quien), personal.findById(c.getRegistradoPor().getId()).orElseThrow());
    }

    public List<ComunicacionResponse> listar(TipoReferenciaFalla tipo, UUID referenciaId) {
        return comunicaciones.findByReferenciaTipoAndReferenciaIdOrderByCreadoEnDesc(tipo, referenciaId).stream()
                .map(c -> toResponse(c, c.getRegistradoPor()))
                .toList();
    }

    /** Destinatario configurado; se expone para que el frontend muestre a quién se enviará. */
    public String destinatarioConfigurado() {
        return vacio(correoSupervisor) ? null : correoSupervisor.trim();
    }

    // ---------------------------------------------------------------- Auxiliares

    private ComunicacionFalla enviar(ComunicacionFalla c, Personal quien) {
        c.iniciarIntento();
        try {
            CorreoServicio.Envio envio = correo.enviar(c.getDestinatario(), c.getAsunto(), c.getMensaje());
            c.marcarEnviado(envio.fecha(), envio.messageId());
        } catch (CorreoServicio.CorreoException e) {
            c.marcarFallido(e.getMessage());
        }
        ComunicacionFalla guardada = comunicaciones.save(c);
        if (guardada.getEstado() == EstadoEnvio.ENVIADO
                && guardada.getReferenciaTipo() == TipoReferenciaFalla.INFRAESTRUCTURA) {
            tx.executeWithoutResult(s -> registrosInfra.findById(guardada.getReferenciaId()).ifPresent(reg ->
                    reg.registrarComunicacionEnviada(guardada.getFechaEnvio() != null ? guardada.getFechaEnvio()
                            : Instant.now(), "Correo: " + guardada.getAsunto(), personal.getReferenceById(quien.getId()))));
        }
        return guardada;
    }

    private String destinatario() {
        String d = destinatarioConfigurado();
        if (d == null) {
            throw new BusinessException("No hay correo del supervisor del contrato configurado (CORREO_SUPERVISOR); "
                    + "solicite al administrador que lo configure");
        }
        return d;
    }

    private static void exigirPermiso(Personal quien, TipoReferenciaFalla tipo) {
        if (tipo.comunicablePorCualquierRol()) {
            return;
        }
        if (quien.getRol() != Rol.SUPERVISOR && quien.getRol() != Rol.OPERADOR_EMBARCACION) {
            throw new ForbiddenException("Solo supervisores y operadores de embarcación comunican esta novedad");
        }
    }

    public record Contenido(String asunto, String mensaje) { }

    private Contenido contenido(TipoReferenciaFalla tipo, UUID id, Personal quien) {
        Contenido c = switch (tipo) {
            case INFRAESTRUCTURA -> contenidoInfraestructura(id, quien);
            case OPERACION -> contenidoOperacion(id);
            case SUSPENSION -> contenidoSuspension(id);
            case MANTENIMIENTO -> contenidoMantenimiento(id);
        };
        String asunto = c.asunto().length() > 200 ? c.asunto().substring(0, 200) : c.asunto();
        String mensaje = tipo == TipoReferenciaFalla.INFRAESTRUCTURA ? c.mensaje() : c.mensaje() + pie(quien, Instant.now());
        return new Contenido(asunto, mensaje);
    }

    /** Bitácora del viaje: datos del zarpe, verificación, condiciones mecánicas, novedades y suspensión. */
    private Contenido contenidoOperacion(UUID id) {
        return tx.execute(s -> {
            Operacion o = operaciones.findById(id).orElseThrow(() -> new NotFoundException("Viaje no encontrado"));
            o.exigirHoraDelZarpe(Instant.now());   // las novedades se comunican desde la hora del zarpe
            Severidad maxima = o.getCondicionesMecanicas().stream().map(NovedadMecanica::getSeveridad)
                    .max(Comparator.naturalOrder()).orElse(null);
            String nombre = legible(o.getEmbarcacion().getNombre().name());
            String asunto = "[BUSINÚ] " + (o.getMotivo() != null ? "Viaje suspendido" : "Novedad en el viaje")
                    + (maxima != null ? " (" + legible(maxima.name()) + ")" : "") + " – " + o.codigo() + " – " + nombre
                    + " – " + o.getEmbarcaderoOrigen().getDescripcion() + " → " + o.getEmbarcaderoDestino().getDescripcion();

            StringBuilder m = new StringBuilder();
            m.append("Se informan las novedades registradas en la bitácora del viaje.\n\n");
            m.append("Viaje: ").append(o.codigo()).append('\n');
            m.append("Embarcación: ").append(nombre).append(" (patente ").append(o.getEmbarcacion().getPatente()).append(")\n");
            m.append("Recorrido: ").append(o.getEmbarcaderoOrigen().getDescripcion()).append(" → ")
                    .append(o.getEmbarcaderoDestino().getDescripcion()).append('\n');
            m.append("Zarpe: ").append(FECHA.format(o.getFechaHoraInicio())).append('\n');
            if (o.getFechaHoraFin() != null) {
                m.append(o.getMotivo() != null ? "Suspensión: " : "Llegada: ").append(FECHA.format(o.getFechaHoraFin())).append('\n');
            }
            m.append("Estado del viaje: ").append(o.getEstado().getDescripcion()).append('\n');
            m.append("Estado de la nave al zarpar: ").append(legible(o.getEstadoNave().name())).append('\n');
            m.append("Clima: ").append(legible(o.getCondicionClimatica().name()))
                    .append(" · Nivel del río: ").append(legible(o.getNivelRio().name())).append('\n');
            m.append("Tripulación: ").append(o.getTripulacion().stream()
                    .map(p -> p.nombreCompleto() + " (" + legible(p.getRol().name()) + ")").sorted()
                    .collect(Collectors.joining(", "))).append('\n');
            m.append("Pasajeros registrados: ").append(o.totalUsuariosTransportados()).append("\n\n");

            List<String> noConforme = noConformes(o.getVerificacion());
            m.append("Verificación previa al zarpe: ");
            if (noConforme.isEmpty()) {
                m.append("conforme\n");
            } else {
                m.append("NO conforme en ").append(String.join(", ", noConforme)).append('\n')
                        .append("Justificación: ").append(o.getJustificacionVerificacion()).append('\n');
            }
            m.append("\nCondiciones mecánicas:\n");
            if (o.getCondicionesMecanicas().isEmpty()) {
                m.append("- Sin novedades mecánicas\n");
            }
            o.getCondicionesMecanicas().forEach(n -> m.append("- ").append(n.getCondicion().getDescripcion())
                    .append(" (severidad ").append(legible(n.getSeveridad().name())).append(")")
                    .append(vacio(n.getDetalle()) ? "" : ": " + n.getDetalle()).append('\n'));
            m.append("\nNovedades de la bitácora:\n").append(o.getNovedades()).append('\n');
            if (o.getMotivo() != null) {
                m.append("\nCausa de la suspensión: ").append(o.getMotivo().getCausa().getDescripcion()).append('\n');
                if (!vacio(o.getMotivo().getDetalle())) m.append("Detalle: ").append(o.getMotivo().getDetalle()).append('\n');
                if (!vacio(o.getMotivo().getAutoridad())) m.append("Autoridad: ").append(o.getMotivo().getAutoridad()).append('\n');
            }
            m.append("\nRegistrado por: ").append(o.getRegistradoPor().nombreCompleto());
            return new Contenido(asunto, m.toString());
        });
    }

    private Contenido contenidoSuspension(UUID id) {
        return tx.execute(s -> {
            SuspensionEmbarcacion x = suspensiones.findById(id)
                    .orElseThrow(() -> new NotFoundException("Suspensión no encontrada"));
            String nombre = legible(x.getEmbarcacion().getNombre().name());
            String asunto = "[BUSINÚ] Embarcación " + nombre + (x.getFechaFin() == null ? " fuera de servicio" : " – suspensión levantada")
                    + " – " + x.getMotivo().getCausa().getDescripcion();
            StringBuilder m = new StringBuilder();
            m.append("Se informa la suspensión de una embarcación registrada en BUSINÚ.\n\n");
            m.append("Embarcación: ").append(nombre).append(" (patente ").append(x.getEmbarcacion().getPatente()).append(")\n");
            m.append("Causa: ").append(x.getMotivo().getCausa().getDescripcion()).append('\n');
            if (!vacio(x.getMotivo().getDetalle())) m.append("Detalle: ").append(x.getMotivo().getDetalle()).append('\n');
            if (!vacio(x.getMotivo().getAutoridad())) m.append("Autoridad: ").append(x.getMotivo().getAutoridad()).append('\n');
            m.append("Desde: ").append(FECHA.format(x.getFechaInicio())).append('\n');
            if (x.getFechaFin() == null) {
                m.append("Estado: vigente (la embarcación no puede zarpar hasta que el supervisor la levante)\n");
            } else {
                m.append("Levantada: ").append(FECHA.format(x.getFechaFin()))
                        .append(x.getLevantadaPor() != null ? " por " + x.getLevantadaPor().nombreCompleto() : "").append('\n');
                if (!vacio(x.getObservacionLevantamiento())) m.append("Observación: ").append(x.getObservacionLevantamiento()).append('\n');
            }
            m.append("\nRegistrada por: ").append(x.getRegistradoPor().nombreCompleto());
            return new Contenido(asunto, m.toString());
        });
    }

    private Contenido contenidoMantenimiento(UUID id) {
        return tx.execute(s -> {
            Mantenimiento x = mantenimientos.findById(id)
                    .orElseThrow(() -> new NotFoundException("Mantenimiento no encontrado"));
            String nombre = legible(x.getEmbarcacion().getNombre().name());
            String asunto = "[BUSINÚ] Mantenimiento " + legible(x.getTipo().name()).toLowerCase() + " – " + nombre
                    + " – " + x.getSistema().getDescripcion();
            StringBuilder m = new StringBuilder();
            m.append("Se informa un mantenimiento registrado en BUSINÚ.\n\n");
            m.append("Embarcación: ").append(nombre).append(" (patente ").append(x.getEmbarcacion().getPatente()).append(")\n");
            m.append("Tipo: ").append(legible(x.getTipo().name())).append('\n');
            m.append("Sistema: ").append(x.getSistema().getDescripcion())
                    .append(x.getMotor() != null ? " (" + x.getMotor().nombre().toLowerCase() + ")" : "").append('\n');
            m.append("Fecha: ").append(FECHA.format(x.getFechaIntervencion())).append('\n');
            if (!vacio(x.getEjecutadoPor())) m.append("Ejecutó: ").append(x.getEjecutadoPor()).append('\n');
            m.append("\nActividades:\n").append(x.getDescripcionActividades()).append('\n');
            m.append("\nNovedades encontradas:\n");
            if (x.getNovedades().isEmpty()) m.append("- Sin novedades\n");
            x.getNovedades().forEach(n -> m.append("- ").append(n.getCondicion().getDescripcion())
                    .append(" (severidad ").append(legible(n.getSeveridad().name())).append(")")
                    .append(vacio(n.getDetalle()) ? "" : ": " + n.getDetalle()).append('\n'));
            if (!x.getRecomendaciones().isEmpty()) {
                m.append("\nRecomendaciones:\n");
                x.getRecomendaciones().forEach(r -> m.append("- ").append(legible(r.getTipo().name())).append(": ")
                        .append(r.getDescripcion()).append('\n'));
            }
            if (x.getProximaIntervencion() != null) {
                m.append("\nPróxima intervención: ").append(FECHA.format(x.getProximaIntervencion())).append('\n');
            }
            m.append("\nRegistrado por: ").append(x.getRegistradoPor().nombreCompleto());
            return new Contenido(asunto, m.toString());
        });
    }

    private static List<String> noConformes(VerificacionPrevia v) {
        List<String> l = new ArrayList<>();
        if (!v.isAceiteMotor()) l.add("aceite del motor");
        if (!v.isCombustible()) l.add("combustible");
        if (!v.isSistemaDireccion()) l.add("sistema de dirección");
        if (!v.isBombaAchique()) l.add("bomba de achique");
        if (!v.isLucesNavegacion()) l.add("luces de navegación");
        if (!v.isChalecosSalvavidas()) l.add("chalecos salvavidas");
        if (!v.isRadioComunicacion()) l.add("radio de comunicación");
        return l;
    }

    /** Correo autocontenido a partir del registro: el supervisor no necesita entrar al sistema para entenderlo. */
    private Contenido contenidoInfraestructura(UUID registroId, Personal quien) {
        return tx.execute(s -> {
            RegistroInfraestructura reg = registrosInfra.findById(registroId)
                    .orElseThrow(() -> new NotFoundException("Registro de infraestructura no encontrado"));
            reg.exigirComunicable();
            AyudaNavegacion a = reg.getAyuda();
            String lugar = a != null
                    ? "Ayuda a la navegación " + a.getCodigo()
                    : "Embarcadero " + reg.getEmbarcadero().getDescripcion();
            String asunto = "[BUSINÚ] Novedad " + reg.getSeveridad() + " – " + lugar + " – " + legible(reg.getComponente().name());

            StringBuilder m = new StringBuilder();
            m.append("Se informa una novedad de infraestructura registrada en BUSINÚ.\n\n");
            m.append("Lugar: ").append(lugar).append('\n');
            m.append("Componente: ").append(legible(reg.getComponente().name())).append('\n');
            m.append("Tipo de registro: ").append(legible(reg.getTipo().name())).append('\n');
            m.append("Estado observado: ").append(legible(reg.getEstadoObservado().name())).append('\n');
            m.append("Severidad: ").append(legible(reg.getSeveridad().name())).append('\n');
            if (!reg.getAspectosAfectados().isEmpty()) {
                m.append("Afecta: ").append(reg.getAspectosAfectados().stream()
                        .map(x -> legible(x.name())).collect(Collectors.joining(", "))).append('\n');
            }
            m.append("Fecha del registro: ").append(FECHA.format(reg.getFechaHora())).append("\n\n");
            m.append("Descripción:\n").append(reg.getDescripcion()).append("\n\n");
            m.append("Acciones realizadas:\n").append(reg.getAccionesRealizadas()).append("\n\n");
            if (reg.isRequiereIntervencionExterna() && reg.getEntidadCompetente() != EntidadCompetente.NO_APLICA) {
                m.append("Requiere intervención de: ").append(legible(reg.getEntidadCompetente().name())).append('\n');
            }
            m.append("Evidencias adjuntas en el sistema: ").append(reg.getEvidencias().size()).append('\n');
            m.append("Registrado por: ").append(reg.getRegistradoPor().nombreCompleto());
            m.append(pie(quien, Instant.now()));
            return new Contenido(asunto, m.toString());
        });
    }

    private static String pie(Personal quien, Instant cuando) {
        return "\n\n—\nComunicado por " + quien.nombreCompleto() + " (" + legible(quien.getRol().name()) + ") el "
                + FECHA.format(cuando) + " mediante BUSINÚ.";
    }

    private static String legible(String constante) {
        String t = constante.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    private Personal buscarPersonal(UUID id) {
        return personal.findById(id).orElseThrow(() -> new NotFoundException("Personal no encontrado"));
    }

    private static ComunicacionResponse toResponse(ComunicacionFalla c, Personal registradoPor) {
        return new ComunicacionResponse(c.getId(), c.getReferenciaTipo(), c.getReferenciaId(), c.getDestinatario(),
                c.getAsunto(), c.getEstado(), c.getCreadoEn(), c.getFechaEnvio(), c.getMessageId(), c.getError(),
                c.getIntentos(), registradoPor.nombreCompleto());
    }
}
