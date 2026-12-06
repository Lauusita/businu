package com.lau.api.servicios;

import com.lau.api.dominio.AyudaNavegacion;
import com.lau.api.dominio.ComunicacionFalla;
import com.lau.api.dominio.Personal;
import com.lau.api.dominio.RegistroInfraestructura;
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

        String asunto;
        String mensaje;
        if (r.referenciaTipo() == TipoReferenciaFalla.INFRAESTRUCTURA) {
            Contenido c = contenidoInfraestructura(r.referenciaId(), quien);
            asunto = vacio(r.asunto()) ? c.asunto() : r.asunto();
            mensaje = vacio(r.mensaje()) ? c.mensaje() : r.mensaje() + "\n\n" + c.mensaje();
        } else {
            exigirReferencia(r.referenciaTipo(), r.referenciaId());
            if (vacio(r.asunto()) || vacio(r.mensaje())) {
                throw new BusinessException("Indique el asunto y el mensaje de la comunicación");
            }
            asunto = r.asunto();
            mensaje = r.mensaje() + pie(quien, Instant.now());
        }

        ComunicacionFalla c = comunicaciones.save(new ComunicacionFalla(r.referenciaTipo(), r.referenciaId(),
                destinatario, asunto, mensaje, quien));
        return toResponse(enviar(c, quien), quien);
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

    private void exigirReferencia(TipoReferenciaFalla tipo, UUID id) {
        boolean existe = switch (tipo) {
            case OPERACION -> operaciones.existsById(id);
            case SUSPENSION -> suspensiones.existsById(id);
            case MANTENIMIENTO -> mantenimientos.existsById(id);
            case INFRAESTRUCTURA -> registrosInfra.existsById(id);
        };
        if (!existe) {
            throw new NotFoundException("No existe " + tipo + " con id " + id);
        }
    }

    private record Contenido(String asunto, String mensaje) { }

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
            return new Contenido(asunto.length() > 200 ? asunto.substring(0, 200) : asunto, m.toString());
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
