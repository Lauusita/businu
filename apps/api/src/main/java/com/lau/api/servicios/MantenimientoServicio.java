package com.lau.api.servicios;

import com.lau.api.dominio.Embarcacion;
import com.lau.api.dominio.Mantenimiento;
import com.lau.api.dominio.Motor;
import com.lau.api.dominio.Personal;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;
import com.lau.api.dominio.enums.personal.Rol;
import com.lau.api.dto.mantenimiento.CrearMantenimientoRequest;
import com.lau.api.dto.mantenimiento.MantenimientoResponse;
import com.lau.api.exceptions.BusinessException;
import com.lau.api.exceptions.ForbiddenException;
import com.lau.api.exceptions.NotFoundException;
import com.lau.api.mappers.MantenimientoMapper;
import com.lau.api.repositorio.MantenimientoRepositorio;
import com.lau.api.repositorio.OperacionRepositorio;
import com.lau.api.repositorio.PersonalRepositorio;
import com.lau.api.dominio.NovedadViaje;
import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.enums.mantenimiento.TipoMantenimiento;
import com.lau.api.dominio.enums.operacion.EstadoNovedad;
import com.lau.api.dto.mantenimiento.NovedadPendienteResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro y consulta de intervenciones de mantenimiento (§4.3). */
@Service
@Transactional(readOnly = true)
public class MantenimientoServicio {

    private final MantenimientoRepositorio mantenimientos;
    private final EmbarcacionServicio embarcaciones;
    private final PersonalRepositorio personal;
    private final OperacionRepositorio operaciones;
    private final AdjuntoServicio adjuntoServicio;
    private final MantenimientoMapper mapper;

    public MantenimientoServicio(MantenimientoRepositorio mantenimientos, EmbarcacionServicio embarcaciones,
                                 PersonalRepositorio personal, OperacionRepositorio operaciones,
                                 AdjuntoServicio adjuntoServicio, MantenimientoMapper mapper) {
        this.mantenimientos = mantenimientos;
        this.embarcaciones = embarcaciones;
        this.personal = personal;
        this.operaciones = operaciones;
        this.adjuntoServicio = adjuntoServicio;
        this.mapper = mapper;
    }

    // ---------------------------------------------------------------- Registro

    @Transactional
    public MantenimientoResponse registrar(CrearMantenimientoRequest r, UUID usuarioId) {
        Personal registrador = buscarPersonal(usuarioId);
        if (registrador.getRol() != Rol.OPERADOR_EMBARCACION && registrador.getRol() != Rol.SUPERVISOR) {
            throw new ForbiddenException("Solo operadores de embarcación y supervisores registran mantenimientos");
        }
        if (r.novedadesResueltas() != null && !r.novedadesResueltas().isEmpty()
                && r.tipo() != TipoMantenimiento.CORRECTIVO) {
            throw new BusinessException("Solo un mantenimiento correctivo puede resolver novedades reportadas en los viajes");
        }

        Embarcacion embarcacion = embarcaciones.buscar(r.embarcacionId());
        if (operaciones.existsByEmbarcacionIdAndEstado(embarcacion.getId(), EstadoOperacion.EN_CURSO)) {
            throw new BusinessException("La embarcación tiene una operación en curso: "
                    + "finalícela o suspéndala antes de registrar el mantenimiento");
        }
        Motor motor = r.motorId() == null ? null : embarcacion.getMotores().stream()
                .filter(m -> m.getId().equals(r.motorId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("El motor indicado no pertenece a " + embarcacion.getNombre()));

        Mantenimiento m = new Mantenimiento(embarcacion, motor, r.tipo(), r.sistema(), r.fechaIntervencion(),
                r.descripcionActividades(), r.ejecutadoPor(), buscarPersonal(r.responsableId()), registrador,
                r.costoManoObra());
        m.registrarRepuestos(mapper.toRepuestos(r.repuestos()));
        m.registrarNovedades(mapper.toNovedades(r.novedades()));
        m.registrarRecomendaciones(mapper.toRecomendaciones(r.recomendaciones()));
        m.programarProximaIntervencion(r.proximaIntervencion(), r.condicionProximaIntervencion());

        if (r.soporteIds() != null) {
            r.soporteIds().forEach(id -> m.agregarSoporte(adjuntoServicio.vincular(id, registrador)));
        }
        Mantenimiento guardado = mantenimientos.save(m);
        resolverNovedades(guardado, r.novedadesResueltas());
        return mapper.toResponse(guardado);
    }

    /**
     * Cierra las novedades de viajes que resuelve la intervención: deben existir, ser de la misma
     * embarcación, estar abiertas y haberse reportado antes de la fecha de la intervención.
     */
    private void resolverNovedades(Mantenimiento m, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        Set<UUID> pedidas = new HashSet<>(ids);
        List<Operacion> viajes = operaciones.conNovedades(pedidas);
        Set<UUID> encontradas = new HashSet<>();
        viajes.forEach(o -> o.getCondicionesMecanicas().stream().map(NovedadViaje::getId)
                .filter(pedidas::contains).forEach(encontradas::add));
        if (!encontradas.containsAll(pedidas)) {
            throw new NotFoundException("Alguna de las novedades a resolver no existe");
        }
        viajes.forEach(o -> o.resolverNovedades(pedidas, m));
        operaciones.flush();
    }

    // ---------------------------------------------------------------- Consultas

    /** Novedades mecánicas abiertas de los viajes de la embarcación, las más recientes primero. */
    public List<NovedadPendienteResponse> novedadesAbiertas(UUID embarcacionId) {
        embarcaciones.buscar(embarcacionId);
        return operaciones.conNovedadesEn(embarcacionId, EstadoNovedad.ABIERTA).stream()
                .flatMap(o -> o.getCondicionesMecanicas().stream().filter(NovedadViaje::abierta)
                        .map(n -> NovedadPendienteResponse.desde(o, n)))
                .toList();
    }

    public MantenimientoResponse obtener(UUID id) {
        return mapper.toResponse(mantenimientos.findById(id)
                .orElseThrow(() -> new NotFoundException("Mantenimiento no encontrado")));
    }

    // ---------------------------------------------------------------- Auxiliares

    private Personal buscarPersonal(UUID id) {
        return personal.findById(id).orElseThrow(() -> new NotFoundException("Personal no encontrado"));
    }
}