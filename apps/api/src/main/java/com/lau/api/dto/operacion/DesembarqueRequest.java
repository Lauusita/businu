package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Pasajeros que bajan en una parada intermedia. */
public record DesembarqueRequest(
        @NotNull Embarcaderos embarcadero,
        @Min(1) @Max(500) int cantidad,
        @Min(0) Integer conBicicleta,           // opcional: de los que bajan, cuántos con bicicleta
        @Min(0) Integer enBrazos,               // opcional: de los que bajan, cuántos niños en brazos
        Instant fechaHora) {     // opcional: momento de captura en el dispositivo
}
