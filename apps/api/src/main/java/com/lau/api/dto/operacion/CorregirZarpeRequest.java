package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Corrección de datos del zarpe mal registrados en un viaje en curso. Un campo en null no se modifica.
 * El motivo queda en las observaciones del viaje y en la auditoría.
 */
public record CorregirZarpeRequest(
        Instant fechaHoraInicio,
        Embarcaderos embarcaderoOrigen,
        Embarcaderos embarcaderoDestino,
        List<@Valid LecturaHorometroRequest> lecturasHorometro,
        @NotBlank(message = "Indique el motivo de la corrección") @Size(max = 500) String motivo) {
}
