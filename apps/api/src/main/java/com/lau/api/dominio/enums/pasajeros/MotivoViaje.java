package com.lau.api.dominio.enums.pasajeros;

import lombok.Getter;

/** Motivo por el que viajan los usuarios del abordaje. Cada persona se cuenta una sola vez, por su motivo principal. */
@Getter
public enum MotivoViaje {
    ESTUDIO("Estudio"),
    TRABAJO("Trabajo"),
    TURISMO("Turismo"),
    MOVILIDAD("Movilidad");          // solo desplazarse de un lugar a otro (diligencias, visitas, compras…)

    private final String descripcion;

    MotivoViaje(String descripcion) {
        this.descripcion = descripcion;
    }
}
