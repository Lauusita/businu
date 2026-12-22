package com.lau.api.dto.mantenimiento;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lau.api.dominio.NovedadViaje;
import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.enums.mantenimiento.SistemaIntervenido;
import com.lau.api.dominio.enums.operacion.CondicionesMecanicas;
import com.lau.api.dominio.enums.operacion.EstadoNovedad;
import com.lau.api.dominio.enums.seguimiento.Severidad;
import java.time.Instant;
import java.util.UUID;

/**
 * Novedad mecánica reportada en un viaje, vista desde el mantenimiento: las abiertas que una intervención
 * puede resolver y las que ya resolvió. {@code sistema} es el sistema que suele intervenirse para resolverla.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NovedadPendienteResponse(
        UUID id,
        UUID operacionId,
        String codigoViaje,
        Instant fechaViaje,
        CondicionesMecanicas condicion,
        String condicionDescripcion,
        Severidad severidad,
        String detalle,
        SistemaIntervenido sistema,
        EstadoNovedad estado,
        Instant fechaResolucion,
        UUID mantenimientoId) {

    public static NovedadPendienteResponse desde(Operacion o, NovedadViaje n) {
        return new NovedadPendienteResponse(n.getId(), o.getId(), o.codigo(), o.getFechaHoraInicio(),
                n.getCondicion(), n.getCondicion().getDescripcion(), n.getSeveridad(), n.getDetalle(),
                n.getCondicion().getSistema(), n.getEstado(), n.getFechaResolucion(),
                n.getMantenimiento() == null ? null : n.getMantenimiento().getId());
    }
}
