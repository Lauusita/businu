package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/**
 * Viaje agendado con anticipación: solo la embarcación, el recorrido y la hora del zarpe. Tripulación,
 * verificación previa y condiciones se registran al iniciar el zarpe.
 */
public record ProgramarViajeRequest(
        @NotNull UUID embarcacionId,
        @NotNull Embarcaderos embarcaderoOrigen,
        @NotNull Embarcaderos embarcaderoDestino,
        @NotNull Instant fechaHoraInicio) {
}
