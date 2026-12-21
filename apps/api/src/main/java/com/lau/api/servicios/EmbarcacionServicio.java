package com.lau.api.servicios;

import com.lau.api.dominio.Embarcacion;
import com.lau.api.dominio.Mantenimiento;
import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.VerificacionPrevia;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import com.lau.api.repositorio.OperacionRepositorio;
import java.util.ArrayList;
import org.springframework.data.domain.PageRequest;
import com.lau.api.dominio.enums.mantenimiento.TipoMantenimiento;
import com.lau.api.dto.embarcacion.EmbarcacionResponse;
import com.lau.api.dto.embarcacion.HojaDeVidaResponse;
import com.lau.api.exceptions.NotFoundException;
import com.lau.api.mappers.EmbarcacionMapper;
import com.lau.api.mappers.MantenimientoMapper;
import com.lau.api.repositorio.EmbarcacionRepositorio;
import com.lau.api.repositorio.MantenimientoRepositorio;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas sobre las embarcaciones, incluida su hoja de vida (§4.3). */
@Service
@Transactional(readOnly = true)
public class EmbarcacionServicio {
    private final EmbarcacionRepositorio embarcaciones;
    private final MantenimientoRepositorio mantenimientos;
    private final EmbarcacionMapper mapper;
    private final MantenimientoMapper mantenimientoMapper;
    private final OperacionRepositorio operaciones;

    public EmbarcacionServicio(EmbarcacionRepositorio embarcaciones, MantenimientoRepositorio mantenimientos,
                               EmbarcacionMapper mapper, MantenimientoMapper mantenimientoMapper,
                               OperacionRepositorio operaciones) {
        this.embarcaciones = embarcaciones;
        this.mantenimientos = mantenimientos;
        this.mapper = mapper;
        this.mantenimientoMapper = mantenimientoMapper;
        this.operaciones = operaciones;
    }

    /** Para otros servicios (mantenimiento, operación, combustible). */
    public EmbarcacionResponse find(UUID id) {
        return embarcaciones.findById(id).map(mapper::toResponse).orElseThrow(() -> new NotFoundException("Embarcación no encontrada"));
    }

    public Embarcacion buscar(UUID id) {
        return embarcaciones.findById(id).orElseThrow(() -> new NotFoundException("Embarcación no encontrada"));
    }
    public List<EmbarcacionResponse> listar() {
        return embarcaciones.findAll().stream().map(mapper::toResponse).toList();
    }

    /** Hoja de vida: la embarcación con sus motores y todas sus intervenciones. Se calcula, no se guarda. */
    public HojaDeVidaResponse hojaDeVida(UUID embarcacionId) {
        Embarcacion embarcacion = embarcaciones.findById(embarcacionId).orElseThrow(() -> new NotFoundException("Embarcación no encontrada"));
        List<Mantenimiento> lista = mantenimientos.findByEmbarcacionIdOrderByFechaIntervencionDesc(embarcacionId);
        Instant ahora = Instant.now();

        Instant ultima = lista.isEmpty() ? null : lista.get(0).getFechaIntervencion();
        Instant proxima = lista.stream()
                .map(Mantenimiento::getProximaIntervencion)
                .filter(Objects::nonNull)
                .filter(f -> f.isAfter(ahora))
                .min(Comparator.naturalOrder())
                .orElse(null);
        BigDecimal costoTotal = lista.stream().map(Mantenimiento::costoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new HojaDeVidaResponse(
                mapper.toResponse(embarcacion),
                lista.size(),
                lista.stream().filter(m -> m.getTipo() == TipoMantenimiento.PREVENTIVO).count(),
                lista.stream().filter(m -> m.getTipo() == TipoMantenimiento.CORRECTIVO).count(),
                ultima,
                proxima,
                costoTotal,
                lista.stream().map(mantenimientoMapper::toResponse).toList(),
                resumenZarpes(embarcacionId),
                operaciones.zarpesConNovedades(embarcacionId, EstadoOperacion.SUSPENDIDA, PageRequest.of(0, 50))
                        .stream().map(EmbarcacionServicio::novedadZarpe).toList());
    }

    private HojaDeVidaResponse.ResumenZarpes resumenZarpes(UUID embarcacionId) {
        OperacionRepositorio.TotalesZarpes t = operaciones.totalesZarpes(embarcacionId);
        return new HojaDeVidaResponse.ResumenZarpes(largo(t.getTotal()), largo(t.getFinalizados()),
                largo(t.getSuspendidos()), largo(t.getEnCurso()), decimal(t.getHorasNavegacion()),
                decimal(t.getHorasMotor()), largo(t.getPasajeros()), t.getUltimoZarpe(),
                operaciones.contarZarpesConNovedades(embarcacionId, EstadoOperacion.SUSPENDIDA));
    }

    private static HojaDeVidaResponse.NovedadZarpe novedadZarpe(Operacion o) {
        VerificacionPrevia v = o.getVerificacion();
        List<String> noConforme = new ArrayList<>();
        if (!v.isAceiteMotor()) noConforme.add("Aceite del motor");
        if (!v.isCombustible()) noConforme.add("Combustible");
        if (!v.isSistemaDireccion()) noConforme.add("Sistema de dirección");
        if (!v.isBombaAchique()) noConforme.add("Bomba de achique");
        if (!v.isLucesNavegacion()) noConforme.add("Luces de navegación");
        if (!v.isChalecosSalvavidas()) noConforme.add("Chalecos salvavidas");
        if (!v.isRadioComunicacion()) noConforme.add("Radio de comunicación");
        String novedades = Operacion.SIN_NOVEDADES.equals(o.getNovedades()) ? null : o.getNovedades();
        return new HojaDeVidaResponse.NovedadZarpe(o.getId(), o.codigo(), o.getFechaHoraInicio(),
                o.getEmbarcaderoOrigen().getDescripcion(), o.getEmbarcaderoDestino().getDescripcion(), o.getEstado(),
                o.getEstadoNave(), noConforme.isEmpty(), noConforme,
                noConforme.isEmpty() ? null : o.getJustificacionVerificacion(),
                NovedadMecanicaDTO.deViaje(o.getCondicionesMecanicas()), novedades,
                o.getMotivo() == null ? null : o.getMotivo().getCausa().getDescripcion(),
                o.getMotivo() == null ? null : o.getMotivo().getDetalle(),
                o.getRegistradoPor().nombreCompleto());
    }

    private static long largo(Number n) {
        return n == null ? 0 : n.longValue();
    }

    private static BigDecimal decimal(Number n) {
        return n == null ? BigDecimal.ZERO : new BigDecimal(n.toString());
    }
}