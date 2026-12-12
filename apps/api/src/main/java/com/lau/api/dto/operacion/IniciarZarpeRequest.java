package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.CondicionClimatica;
import com.lau.api.dominio.enums.operacion.EstadoNave;
import com.lau.api.dominio.enums.operacion.NivelRio;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Completa el zarpe de un viaje programado: lo mismo que un zarpe directo, sin embarcación ni recorrido. */
public record IniciarZarpeRequest(
        Instant fechaHoraInicio,                                  // opcional: si falta, ahora
        @NotNull EstadoNave estadoNave,
        @NotNull @Valid VerificacionPreviaDTO verificacion,
        @Size(max = 1000) String justificacionVerificacion,
        @NotNull CondicionClimatica condicionClimatica,
        List<@Valid NovedadMecanicaDTO> condicionesMecanicas,
        @NotNull NivelRio nivelRio,
        @NotEmpty Set<UUID> tripulacionIds,
        List<@Valid LecturaHorometroRequest> lecturasHorometro) {
}
