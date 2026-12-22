package com.lau.api.dto.comun;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lau.api.dominio.NovedadMecanica;
import com.lau.api.dominio.NovedadViaje;
import com.lau.api.dominio.enums.operacion.CondicionesMecanicas;
import com.lau.api.dominio.enums.operacion.EstadoNovedad;
import com.lau.api.dominio.enums.seguimiento.Severidad;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Novedad mecánica en requests y responses de operación y de mantenimiento. En las respuestas de un
 * viaje lleva además su id y su seguimiento (estado, fecha de resolución y mantenimiento que la resolvió);
 * en los requests esos campos se ignoran.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NovedadMecanicaDTO(
        @NotNull String condicion,
        @NotNull Severidad severidad,
        @Size(max = 2000) String detalle,             // obligatorio si condicion = OTRA
        UUID id,
        EstadoNovedad estado,
        Instant fechaResolucion,
        UUID mantenimientoId) {

    public NovedadMecanicaDTO(String condicion, Severidad severidad, String detalle) {
        this(condicion, severidad, detalle, null, null, null, null);
    }

    public NovedadMecanica toDominio() {
        return new NovedadMecanica(CondicionesMecanicas.valueOf(condicion), severidad, detalle);
    }

    public static NovedadMecanicaDTO desde(NovedadMecanica n) {
        return new NovedadMecanicaDTO(n.getCondicion().getDescripcion(), n.getSeveridad(), n.getDetalle());
    }

    public static NovedadMecanicaDTO desde(NovedadViaje n) {
        return new NovedadMecanicaDTO(n.getCondicion().getDescripcion(), n.getSeveridad(), n.getDetalle(),
                n.getId(), n.getEstado(), n.getFechaResolucion(),
                n.getMantenimiento() == null ? null : n.getMantenimiento().getId());
    }

    /** null o vacío → lista vacía (= sin novedad). */
    public static List<NovedadMecanica> toDominio(List<NovedadMecanicaDTO> lista) {
        return lista == null ? List.of() : lista.stream().map(NovedadMecanicaDTO::toDominio).toList();
    }

    public static List<NovedadMecanicaDTO> desde(List<NovedadMecanica> lista) {
        return lista.stream().map(NovedadMecanicaDTO::desde).toList();
    }

    public static List<NovedadMecanicaDTO> deViaje(List<NovedadViaje> lista) {
        return lista.stream().map(NovedadMecanicaDTO::desde).toList();
    }
}
