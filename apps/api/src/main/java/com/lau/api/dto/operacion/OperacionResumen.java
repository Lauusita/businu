package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaciones;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;
import java.time.Instant;
import java.util.UUID;

/** Versión liviana para listados. */
public record OperacionResumen(
        UUID id,
        String codigo,
        Embarcaciones embarcacion,
        String embarcaderoOrigen,
        String embarcaderoDestino,
        Instant fechaHoraInicio,
        Instant fechaHoraFin,
        Instant fechaHoraProgramada,
        EstadoOperacion estado,
        int totalUsuariosTransportados) {
}