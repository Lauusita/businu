package com.lau.api.servicios;

import com.lau.api.config.HorarioOperacion;
import com.lau.api.dominio.Embarcacion;
import com.lau.api.dominio.MotivoSuspension;
import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.Personal;
import com.lau.api.dominio.enums.operacion.Embarcaderos;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;
import com.lau.api.dominio.enums.personal.Rol;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import com.lau.api.dto.operacion.*;
import com.lau.api.especificaciones.OperacionSpecs;
import com.lau.api.exceptions.BusinessException;
import com.lau.api.exceptions.ForbiddenException;
import com.lau.api.exceptions.NotFoundException;
import com.lau.api.mappers.OperacionMapper;
import com.lau.api.dominio.enums.comunicacion.TipoReferenciaFalla;
import com.lau.api.repositorio.AbastecimientoRepositorio;
import com.lau.api.repositorio.ComunicacionFallaRepositorio;
import com.lau.api.repositorio.EmbarcacionRepositorio;
import com.lau.api.repositorio.OperacionRepositorio;
import com.lau.api.repositorio.PersonalRepositorio;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OperacionServicio {

    private final OperacionRepositorio operaciones;
    private final EmbarcacionRepositorio embarcaciones;
    private final PersonalRepositorio personal;
    private final OperacionMapper mapper;
    private final HorarioOperacion horario;
    private final SuspensionServicio suspensiones;
    private final AbastecimientoRepositorio abastecimientos;
    private final ComunicacionFallaRepositorio comunicacionesFalla;

    public OperacionServicio(OperacionRepositorio operaciones, EmbarcacionRepositorio embarcaciones,
                             PersonalRepositorio personal, OperacionMapper mapper, HorarioOperacion horario,
                             SuspensionServicio suspensiones, AbastecimientoRepositorio abastecimientos,
                             ComunicacionFallaRepositorio comunicacionesFalla) {
        this.comunicacionesFalla = comunicacionesFalla;
        this.suspensiones = suspensiones;
        this.abastecimientos = abastecimientos;
        this.operaciones = operaciones;
        this.embarcaciones = embarcaciones;
        this.personal = personal;
        this.mapper = mapper;
        this.horario = horario;
    }

    // ---------------------------------------------------------------- Consultas

    public OperacionResponse obtener(UUID id) {
        return mapper.toResponse(buscar(id));
    }

    public Page<OperacionResumen> listar(OperacionFilter filter, Pageable pageable) {
        return operaciones.findAll(OperacionSpecs.de(filter), pageable).map(mapper::toResumen);
    }

    /** Para el taquillero: operaciones en curso en las que se puede abordar en su embarcadero. */
    public List<OperacionResumen> abiertasEn(Embarcaderos embarcadero) {
        Instant ahora = Instant.now();
        return operaciones.findByEstadoOrderByFechaHoraInicio(EstadoOperacion.EN_CURSO).stream()
                .filter(o -> !o.getFechaHoraInicio().isAfter(ahora))        // pasajeros desde la hora del zarpe
                .filter(o -> embarcadero == null || o.admiteAbordajeEn(embarcadero))
                .map(mapper::toResumen)
                .toList();
    }

    // ---------------------------------------------------------------- Creación (zarpe)

    @Transactional
    public OperacionResponse crear(CrearOperacionRequest r, UUID personalId) {
        Personal registrador = exigirQuienZarpa(personalId);
        Embarcacion embarcacion = buscarEmbarcacion(r.embarcacionId());
        exigirEmbarcacionLibre(embarcacion);

        Instant inicio = ahoraSiNulo(r.fechaHoraInicio());
        horario.exigirZarpePermitido(inicio);

        Operacion op = new Operacion(embarcacion, r.embarcaderoOrigen(), r.embarcaderoDestino(),
                inicio, r.estadoNave(), mapper.toVerificacion(r.verificacion()),
                r.justificacionVerificacion(), r.condicionClimatica(), r.nivelRio(),
                NovedadMecanicaDTO.toDominio(r.condicionesMecanicas()), registrador);
        completarZarpe(op, registrador, r.tripulacionIds(), r.lecturasHorometro());
        return mapper.toResponse(operaciones.save(op));
    }

    // ---------------------------------------------------------------- Viajes programados

    /**
     * Agenda un viaje: solo se asigna la embarcación, el recorrido y la hora. La tripulación, la verificación
     * previa, los pasajeros y las novedades se registran cuando llegue la hora del zarpe ({@link #iniciar}).
     */
    @Transactional
    public OperacionResponse programar(ProgramarViajeRequest r, UUID personalId) {
        Personal quien = exigirQuienZarpa(personalId);
        Embarcacion embarcacion = buscarEmbarcacion(r.embarcacionId());
        validarProgramacion(embarcacion, r.fechaHoraInicio(), null);
        Operacion op = Operacion.programar(embarcacion, r.embarcaderoOrigen(), r.embarcaderoDestino(),
                r.fechaHoraInicio(), quien);
        return mapper.toResponse(operaciones.save(op));
    }

    @Transactional
    public OperacionResponse reprogramar(UUID id, ReprogramarViajeRequest r, UUID usuarioId) {
        Operacion op = buscarProgramadoParaModificar(id, usuarioId);
        Embarcacion embarcacion = r.embarcacionId() != null ? buscarEmbarcacion(r.embarcacionId()) : op.getEmbarcacion();
        Instant hora = r.fechaHoraInicio() != null ? r.fechaHoraInicio() : op.getFechaHoraInicio();
        validarProgramacion(embarcacion, hora, op.getId());
        op.reprogramar(embarcacion, r.embarcaderoOrigen(), r.embarcaderoDestino(), hora);
        return mapper.toResponse(op);
    }

    /** Elimina un viaje programado que no se va a realizar (no tiene pasajeros ni bitácora). */
    @Transactional
    public void cancelarProgramacion(UUID id, UUID usuarioId) {
        Operacion op = buscarProgramadoParaModificar(id, usuarioId);
        operaciones.delete(op);
    }

    /**
     * Llegó la hora del viaje programado: se completa el zarpe (tripulación, verificación previa,
     * condiciones y horómetros) y el viaje pasa a EN_CURSO. Desde ese momento se registran pasajeros y novedades.
     */
    @Transactional
    public OperacionResponse iniciar(UUID id, IniciarZarpeRequest r, UUID personalId) {
        Personal quien = exigirQuienZarpa(personalId);
        Operacion op = buscar(id);
        if (!op.esProgramado()) {
            throw new BusinessException("El viaje ya zarpó: está " + op.getEstado().getDescripcion().toLowerCase());
        }
        Instant ahora = Instant.now();
        if (op.getFechaHoraInicio().isAfter(ahora)) {
            throw new BusinessException("El viaje está programado para "
                    + java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm a", java.util.Locale.forLanguageTag("es-CO"))
                            .format(op.getFechaHoraInicio().atZone(horario.zona()))
                    + ": el zarpe se registra cuando llegue la hora");
        }
        exigirEmbarcacionLibre(op.getEmbarcacion());
        Instant inicio = ahoraSiNulo(r.fechaHoraInicio());
        horario.exigirZarpePermitido(inicio);
        op.zarpar(inicio, r.estadoNave(), mapper.toVerificacion(r.verificacion()), r.justificacionVerificacion(),
                r.condicionClimatica(), r.nivelRio(), NovedadMecanicaDTO.toDominio(r.condicionesMecanicas()));
        completarZarpe(op, quien, r.tripulacionIds(), r.lecturasHorometro());
        return mapper.toResponse(op);
    }

    private void validarProgramacion(Embarcacion embarcacion, Instant hora, UUID excluir) {
        if (!hora.isAfter(Instant.now())) {
            throw new BusinessException("La hora del viaje programado ya pasó: registre el zarpe directamente");
        }
        horario.exigirZarpePermitido(hora);
        suspensiones.exigirSinSuspensionVigente(embarcacion.getId());     // R48
        // Misma embarcación y mismo minuto: el número del viaje (inicial + fecha + hora) quedaría repetido
        Instant minuto = hora.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        boolean ocupada = operaciones.findByEmbarcacionIdAndFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThan(
                        embarcacion.getId(), minuto, minuto.plusSeconds(60)).stream()
                .anyMatch(o -> !o.getId().equals(excluir) && o.getEstado() != EstadoOperacion.SUSPENDIDA);
        if (ocupada) {
            throw new BusinessException("La embarcación " + embarcacion.getNombre()
                    + " ya tiene un viaje a esa hora");
        }
    }

    // ---------------------------------------------------------------- Zarpe: partes comunes

    private Personal exigirQuienZarpa(UUID personalId) {
        Personal registrador = buscarPersonal(personalId);
        exigirRol(registrador, Rol.OPERADOR_EMBARCACION, Rol.SUPERVISOR);
        if (!registrador.isContratoActivo()) {
            throw new BusinessException("Su contrato no se encuentra activo: no puede registrar operaciones");
        }
        return registrador;
    }

    private Embarcacion buscarEmbarcacion(UUID id) {
        return embarcaciones.findById(id).orElseThrow(() -> new NotFoundException("Embarcación no encontrada"));
    }

    private void exigirEmbarcacionLibre(Embarcacion embarcacion) {
        if (operaciones.existsByEmbarcacionIdAndEstado(embarcacion.getId(), EstadoOperacion.EN_CURSO)) {
            throw new BusinessException("La embarcación " + embarcacion.getNombre()
                    + " ya tiene una operación en curso: finalícela o suspéndala antes de abrir otra");
        }
        suspensiones.exigirSinSuspensionVigente(embarcacion.getId());     // R48
    }

    /** Tripulación, horómetros iniciales y cargues de combustible del zarpe (directo o programado). */
    private void completarZarpe(Operacion op, Personal registrador, Set<UUID> tripulacionIds,
                                List<LecturaHorometroRequest> lecturasHorometro) {
        Set<UUID> ids = new LinkedHashSet<>(tripulacionIds);
        if (registrador.getRol() == Rol.OPERADOR_EMBARCACION) {
            ids.add(registrador.getId());                    // quien zarpa va a bordo
        }
        for (UUID id : ids) {
            Personal p = buscarPersonal(id);
            validarTripulante(p);
            op.agregarTripulante(p);
        }

        // Respaldo en BD por si la bandera de disponibilidad quedó desincronizada
        Set<UUID> tripulantes = op.getTripulacion().stream().map(Personal::getId).collect(Collectors.toSet());
        boolean enOtra = op.getId() == null
                ? operaciones.existsByEstadoAndTripulacion_IdIn(EstadoOperacion.EN_CURSO, tripulantes)
                : operaciones.existsByEstadoAndTripulacion_IdInAndIdNot(EstadoOperacion.EN_CURSO, tripulantes, op.getId());
        if (enOtra) {
            throw new BusinessException("Uno o más tripulantes ya están en otra operación en curso");
        }
        if (op.cantidadDeOperadores() < 2) {
            throw new BusinessException("Deben haber 2 operadores de embarcación para iniciar la operación");
        }
        if (!op.contieneGuia()) {
            throw new BusinessException("La tripulación debe incluir un guía de turismo (§7.1.4)");
        }

        op.registrarHorometrosIniciales(lecturas(lecturasHorometro));   // R37

        // R16: los cargues de combustible hechos desde el viaje anterior quedan en esta bitácora
        Embarcacion embarcacion = op.getEmbarcacion();
        Instant inicio = op.getFechaHoraInicio();
        Instant desde = operaciones
                .findFirstByEmbarcacionIdAndFechaHoraFinLessThanEqualOrderByFechaHoraFinDesc(embarcacion.getId(), inicio)
                .map(Operacion::getFechaHoraFin)
                .orElse(Instant.EPOCH);
        op.registrarCargues(abastecimientos
                .findByEmbarcacionIdAndOperacionIsNullAndFechaHoraGreaterThanAndFechaHoraLessThanEqualOrderByFechaHora(
                        embarcacion.getId(), desde, inicio));

        op.getTripulacion().forEach(p -> p.setDisponibilidad(false));
    }

    // ---------------------------------------------------------------- Actualización y acciones

    /**
     * Actualiza la bitácora del viaje en curso: condiciones, novedades y observaciones, y corrige datos del
     * zarpe mal registrados (hora, recorrido, horómetro inicial). La corrección exige un motivo, que queda en
     * las observaciones junto con los cambios.
     */
    @Transactional
    public OperacionResponse actualizar(UUID id, ActualizarOperacionRequest r, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Instant ahora = Instant.now();
        if (r.fechaHoraInicio() != null && !r.fechaHoraInicio().equals(op.getFechaHoraInicio())) {
            horario.exigirZarpePermitido(r.fechaHoraInicio());
            exigirMinutoLibre(op, r.fechaHoraInicio());
        }
        List<String> cambios = op.corregirZarpe(r.fechaHoraInicio(), r.embarcaderoOrigen(), r.embarcaderoDestino(),
                lecturas(r.lecturasHorometro()), ahora);
        if (!cambios.isEmpty() && (r.motivoCorreccion() == null || r.motivoCorreccion().isBlank())) {
            // La excepción revierte la transacción: no queda ningún cambio aplicado
            throw new BusinessException("Indique el motivo de la corrección (hora de zarpe, recorrido u horómetro inicial)");
        }

        if (r.actualizaBitacora()) {
            op.exigirHoraDelZarpe(ahora);          // las novedades se registran desde la hora del zarpe
            op.actualizarBitacora(r.condicionClimatica(), r.nivelRio(), r.novedades(), r.observaciones());
            if (r.condicionesMecanicas() != null) {
                op.registrarCondicionesMecanicas(NovedadMecanicaDTO.toDominio(r.condicionesMecanicas()));
            }
        }
        if (!cambios.isEmpty()) {
            Personal quien = buscarPersonal(usuarioId);
            op.anotarObservacion("Corrección del zarpe (" + MOMENTO.format(ahora.atZone(horario.zona())) + ", "
                    + quien.nombreCompleto() + "): " + String.join("; ", cambios) + ". Motivo: "
                    + r.motivoCorreccion().trim());
        }
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse agregarTripulante(UUID id, UUID personalId, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Personal p = buscarPersonal(personalId);
        validarTripulante(p);
        op.agregarTripulante(p);
        p.setDisponibilidad(false);
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse eliminarTripulante(UUID id, UUID personalId, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Personal p = buscarPersonal(personalId);
        op.eliminarTripulante(p);
        p.devolverDisponibilidad();
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse registrarParada(UUID id, ParadaRequest r, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        horario.exigirDentroDeJornada(op.getFechaHoraInicio(), r.horaSalida(), "salida de la parada");
        op.registrarParada(r.embarcadero(), r.horaLlegada(), r.horaSalida());
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse finalizar(UUID id, FinalizarOperacionRequest r, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Instant fin = ahoraSiNulo(r.fechaHoraFin());
        horario.exigirDentroDeJornada(op.getFechaHoraInicio(), fin, "llegada");
        op.registrarHorometrosFinales(lecturas(r.lecturasHorometro()));     // R37
        op.finalizar(fin, r.horometroFinal(), Boolean.TRUE.equals(r.sinPasajeros()));
        liberarTripulacion(op);
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse suspender(UUID id, SuspenderOperacionRequest r, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Instant momento = ahoraSiNulo(r.momento());
        horario.exigirDentroDeJornada(op.getFechaHoraInicio(), momento, "suspensión");
        MotivoSuspension motivo = new MotivoSuspension(r.causa(), r.detalleEfectivo(), r.autoridad());
        op.registrarHorometrosFinales(lecturas(r.lecturasHorometro()));     // R37
        op.suspender(momento, motivo);   // R48: el viaje queda suspendido (definitivo); no bloquea la embarcación
        liberarTripulacion(op);
        return mapper.toResponse(op);
    }

    // ---------------------------------------------------------------- Corrección y anulación

    private static final java.time.format.DateTimeFormatter MOMENTO =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm a", java.util.Locale.forLanguageTag("es-CO"));

    /**
     * Anula un viaje en curso registrado por error (sin pasajeros ni desembarques): se elimina la bitácora,
     * el horómetro de los motores vuelve al valor anterior al zarpe, la tripulación queda disponible y los
     * cargues de combustible pasan al siguiente viaje. El registro eliminado queda en la auditoría con el motivo.
     */
    @Transactional
    public void anular(UUID id, AnularOperacionRequest r, UUID usuarioId) {
        Operacion op = buscarParaModificar(id, usuarioId);
        Personal quien = buscarPersonal(usuarioId);
        op.prepararAnulacion(pisosDeHorometro(op));
        op.anotarObservacion("Viaje anulado (" + MOMENTO.format(Instant.now().atZone(horario.zona())) + ", "
                + quien.nombreCompleto() + "). Motivo: " + r.motivo().trim());
        liberarTripulacion(op);
        comunicacionesFalla.deleteAll(
                comunicacionesFalla.findByReferenciaTipoAndReferenciaIdOrderByCreadoEnDesc(TipoReferenciaFalla.OPERACION, op.getId()));
        operaciones.saveAndFlush(op);          // la auditoría guarda el motivo antes de eliminar
        operaciones.delete(op);
    }

    /** Horómetro de cada motor antes del zarpe, para viajes que no lo guardaron: última lectura final en otro viaje. */
    private Map<UUID, BigDecimal> pisosDeHorometro(Operacion op) {
        Set<UUID> motores = op.getLecturasHorometro().stream()
                .filter(l -> l.getHorometroPrevio() == null)
                .map(l -> l.getMotor().getId())
                .collect(Collectors.toSet());
        Map<UUID, BigDecimal> pisos = new LinkedHashMap<>();
        if (!motores.isEmpty()) {
            for (Object[] fila : operaciones.ultimasLecturasFinales(op.getId(), motores)) {
                pisos.put((UUID) fila[0], (BigDecimal) fila[1]);
            }
        }
        return pisos;
    }

    /** Misma embarcación y mismo minuto: el número del viaje (inicial + fecha + hora) quedaría repetido. */
    private void exigirMinutoLibre(Operacion op, Instant hora) {
        Instant minuto = hora.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        boolean ocupada = operaciones.findByEmbarcacionIdAndFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThan(
                        op.getEmbarcacion().getId(), minuto, minuto.plusSeconds(60)).stream()
                .anyMatch(o -> !o.getId().equals(op.getId()));
        if (ocupada) {
            throw new BusinessException("La embarcación " + op.getEmbarcacion().getNombre() + " ya tiene un viaje a esa hora");
        }
    }

    // ---------------------------------------------------------------- Desembarques

    /**
     * Pasajeros que bajan en una parada intermedia. Lo registran quienes registran abordajes (taquillero,
     * supervisor) y los operadores de la tripulación, que ven bajar a los pasajeros.
     */
    @Transactional
    public OperacionResponse registrarDesembarque(UUID id, DesembarqueRequest r, UUID usuarioId) {
        Operacion op = buscar(id);
        Personal quien = exigirRegistradorDePasajeros(op, usuarioId);
        op.exigirHoraDelZarpe(Instant.now());
        Instant momento = ahoraSiNulo(r.fechaHora());
        horario.exigirDentroDeJornada(op.getFechaHoraInicio(), momento, "hora del desembarque");
        op.registrarDesembarque(r.embarcadero(), r.cantidad(), r.conBicicleta() == null ? 0 : r.conBicicleta(),
                r.enBrazos() == null ? 0 : r.enBrazos(), momento, quien);
        return mapper.toResponse(op);
    }

    @Transactional
    public OperacionResponse eliminarDesembarque(UUID id, UUID desembarqueId, UUID usuarioId) {
        Operacion op = buscar(id);
        exigirRegistradorDePasajeros(op, usuarioId);
        op.eliminarDesembarque(desembarqueId);
        return mapper.toResponse(op);
    }

    private Personal exigirRegistradorDePasajeros(Operacion op, UUID usuarioId) {
        Personal p = buscarPersonal(usuarioId);
        // Igual que el registro de pasajeros: solo la taquilla cuenta pasajeros
        if (p.getRol() == Rol.OPERADOR_EMBARCACION || p.getRol() == Rol.GUIA_TURISTICA) {
            throw new ForbiddenException("Solo el taquillero registra desembarques");
        }
        return p;
    }

    // ---------------------------------------------------------------- Auxiliares

    private Operacion buscar(UUID id) {
        return operaciones.findById(id).orElseThrow(() -> new NotFoundException("Operación no encontrada"));
    }

    private Personal buscarPersonal(UUID id) {
        return personal.findById(id).orElseThrow(() -> new NotFoundException("Personal no encontrado: " + id));
    }

    /** Modifica la bitácora el supervisor o un operador que vaya a bordo. */
    private Operacion buscarParaModificar(UUID operacionId, UUID usuarioId) {
        Operacion op = buscar(operacionId);
        Personal usuario = buscarPersonal(usuarioId);
        boolean autorizado = usuario.getRol() == Rol.SUPERVISOR
                || (usuario.getRol() == Rol.OPERADOR_EMBARCACION && op.esTripulante(usuario));
        if (!autorizado) {
            throw new ForbiddenException("Solo el supervisor o un operador de la tripulación puede modificar esta operación");
        }
        return op;
    }

    /** Modifica o cancela la programación el supervisor o un operador de embarcación. */
    private Operacion buscarProgramadoParaModificar(UUID operacionId, UUID usuarioId) {
        Operacion op = buscar(operacionId);
        Personal usuario = buscarPersonal(usuarioId);
        exigirRol(usuario, Rol.OPERADOR_EMBARCACION, Rol.SUPERVISOR);
        if (!op.esProgramado()) {
            throw new BusinessException("El viaje ya zarpó: solo se modifica o cancela un viaje programado");
        }
        return op;
    }

    /** Toda la tripulación queda disponible, no solo quien cierra (el supervisor no va a bordo). */
    private static void liberarTripulacion(Operacion op) {
        op.getTripulacion().forEach(Personal::devolverDisponibilidad);
    }

    private static void validarTripulante(Personal p) {
        if (!p.isContratoActivo()) {
            throw new BusinessException("El tripulante " + p.nombreCompleto() + " no tiene contrato activo");
        }
        if (!p.isDisponibilidad()) {
            throw new BusinessException("El tripulante " + p.nombreCompleto() + " se encuentra en otra operación");
        }
    }

    private static void exigirRol(Personal p, Rol... permitidos) {
        for (Rol r : permitidos) {
            if (p.getRol() == r) {
                return;
            }
        }
        throw new ForbiddenException("El rol " + p.getRol() + " no puede realizar esta acción");
    }

    /** Lista del request → mapa motorId → lectura (rechaza un motor repetido). */
    private static Map<java.util.UUID, BigDecimal> lecturas(List<LecturaHorometroRequest> lista) {
        Map<java.util.UUID, BigDecimal> mapa = new LinkedHashMap<>();
        if (lista != null) {
            for (LecturaHorometroRequest l : lista) {
                if (mapa.put(l.motorId(), l.lectura()) != null) {
                    throw new BusinessException("El motor " + l.motorId() + " está repetido en las lecturas del horómetro");
                }
            }
        }
        return mapa;
    }

    private static Instant ahoraSiNulo(Instant valor) {
        return valor != null ? valor : Instant.now();
    }
}