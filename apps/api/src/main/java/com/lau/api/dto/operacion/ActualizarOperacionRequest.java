package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.CondicionClimatica;
import com.lau.api.dominio.enums.operacion.Embarcaderos;
import com.lau.api.dominio.enums.operacion.NivelRio;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/**
 * PATCH: solo se modifican los campos que vienen (null = sin cambio). Además de las condiciones y novedades,
 * corrige datos del zarpe mal registrados (hora, recorrido, horómetro inicial); esa corrección exige un motivo,
 * que queda en las observaciones del viaje.
 */
public record ActualizarOperacionRequest(
        CondicionClimatica condicionClimatica,
        NivelRio nivelRio,
        List<@Valid NovedadMecanicaDTO> condicionesMecanicas,     // null = sin cambio; [] = sin novedad
        @Size(max = 2000) String novedades,
        @Size(max = 2000) String observaciones,
        Instant fechaHoraInicio,
        Embarcaderos embarcaderoOrigen,
        Embarcaderos embarcaderoDestino,
        List<@Valid LecturaHorometroRequest> lecturasHorometro,
        @Size(max = 500) String motivoCorreccion) {

    /** Trae algún dato de la bitácora (condiciones, novedades, observaciones). */
    public boolean actualizaBitacora() {
        return condicionClimatica != null || nivelRio != null || condicionesMecanicas != null
                || novedades != null || observaciones != null;
    }
}