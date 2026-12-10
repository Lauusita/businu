package com.lau.api.dominio.enums.pasajeros;

import lombok.Getter;

/**
 * Discapacidad de los usuarios que abordan (acceso por la entrada trasera). Cada persona se cuenta
 * una sola vez, por la condición que más determina su abordaje.
 */
@Getter
public enum TipoDiscapacidad {
    SILLA_DE_RUEDAS("En silla de ruedas"),
    MOVILIDAD_REDUCIDA("Movilidad reducida"),          // muletas, bastón, andador, prótesis
    VISUAL("Visual"),                                  // ciega o con baja visión
    AUDITIVA("Auditiva"),                              // sorda o con hipoacusia
    INTELECTUAL_PSICOSOCIAL("Intelectual o psicosocial"),
    OTRA("Otra");

    private final String descripcion;

    TipoDiscapacidad(String descripcion) {
        this.descripcion = descripcion;
    }
}
