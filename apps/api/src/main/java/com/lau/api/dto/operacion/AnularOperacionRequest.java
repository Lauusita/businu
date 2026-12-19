package com.lau.api.dto.operacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Anulación de un viaje registrado por error. El motivo queda en la auditoría del registro eliminado. */
public record AnularOperacionRequest(
        @NotBlank(message = "Indique el motivo de la anulación") @Size(max = 500) String motivo) {
}
