package com.lau.api.dto.embarcacion;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lau.api.dominio.enums.operacion.EstadoNave;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import com.lau.api.dto.mantenimiento.MantenimientoResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Hoja de vida de una embarcación (§4.3): datos, motores, intervenciones y próxima intervención, y la
 * actividad de zarpes de la bitácora (totales y los zarpes con novedades).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record HojaDeVidaResponse(
        EmbarcacionResponse embarcacion,
        int totalIntervenciones,
        long preventivos,
        long correctivos,
        Instant ultimaIntervencion,             // se omite si no hay intervenciones
        Instant proximaIntervencion,            // la más cercana pendiente; se omite si no hay
        BigDecimal costoTotalMantenimiento,
        List<MantenimientoResponse> intervenciones,
        ResumenZarpes zarpes,
        List<NovedadZarpe> novedadesZarpes) {   // los más recientes (hasta 50); el total está en zarpes.conNovedades

    public record ResumenZarpes(long total, long finalizados, long suspendidos, long enCurso,
                                BigDecimal horasNavegacion, BigDecimal horasMotor, long pasajeros,
                                Instant ultimoZarpe, long conNovedades) { }

    /** Un zarpe con novedades: lo registrado en su bitácora que interesa a la hoja de vida. */
    public record NovedadZarpe(UUID operacionId, String codigo, Instant fechaHoraInicio, String origen, String destino,
                               EstadoOperacion estado, EstadoNave estadoNave, boolean verificacionConforme,
                               List<String> verificacionNoConforme, String justificacionVerificacion,
                               List<NovedadMecanicaDTO> condicionesMecanicas, String novedades,
                               String causaSuspension, String detalleSuspension, String registradoPor) { }
}