package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import java.time.Instant;
import java.util.UUID;

/** Cambios a un viaje programado que aún no ha zarpado. Un campo en null no se modifica. */
public record ReprogramarViajeRequest(
        UUID embarcacionId,
        Embarcaderos embarcaderoOrigen,
        Embarcaderos embarcaderoDestino,
        Instant fechaHoraInicio) {
}
