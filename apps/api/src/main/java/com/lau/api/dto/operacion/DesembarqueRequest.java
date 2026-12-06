package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import java.time.Instant;

/** Pasajeros que bajan en una parada intermedia. */
public record DesembarqueRequest(
        @NotNull Embarcaderos embarcadero,
        @Min(1) @Max(500) int cantidad,
        @PastOrPresent Instant fechaHora) {     // opcional: momento de captura en el dispositivo
}
