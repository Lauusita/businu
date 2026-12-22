package com.lau.api.dominio.enums.operacion;

import com.lau.api.dominio.enums.mantenimiento.SistemaIntervenido;
import lombok.Getter;

/** Condiciones mecánicas y operacionales identificadas durante el viaje (§4.1). */
public enum CondicionesMecanicas {
    RUIDO_ANORMAL_MOTOR("Ruido anormal del motor", SistemaIntervenido.MOTOR),
    SOBRECALENTAMIENTO("Sobrecalentamiento", SistemaIntervenido.MOTOR),
    VIBRACION("Vibración", SistemaIntervenido.MOTOR),
    PERDIDA_POTENCIA("Pérdida de potencia", SistemaIntervenido.MOTOR),
    FALLA_ARRANQUE("Falla de arranque", SistemaIntervenido.MOTOR),
    FUGA_ACEITE("Fuga de aceite", SistemaIntervenido.MOTOR),
    FUGA_COMBUSTIBLE("Fuga de combustible", SistemaIntervenido.MOTOR),
    FALLA_DIRECCION("Falla de dirección", SistemaIntervenido.MOTOR),
    GOLPE_HELICE("Golpe en la hélice", SistemaIntervenido.MOTOR),
    FALLA_ELECTRICA("Falla eléctrica", SistemaIntervenido.ELECTRICO),
    FALLA_LUCES_NAVEGACION("Falla en luces de navegación", SistemaIntervenido.ELECTRICO),
    FALLA_BOMBA_ACHIQUE("Falla en bomba de achique", SistemaIntervenido.ELECTRICO),
    FALLA_AIRE_ACONDICIONADO("Falla en aire acondicionado", SistemaIntervenido.AIRE_ACONDICIONADO),
    INGRESO_AGUA("Ingreso de agua", SistemaIntervenido.CASCO),
    OTRA("Otra", SistemaIntervenido.OTRO);

    @Getter
    private final String descripcion;

    /** Sistema que normalmente se interviene para resolverla: sugiere qué novedades cierra un mantenimiento. */
    @Getter
    private final SistemaIntervenido sistema;

    CondicionesMecanicas(String descripcion, SistemaIntervenido sistema) {
        this.descripcion = descripcion;
        this.sistema = sistema;
    }
}