package com.lau.api.dominio.enums.operacion;

import lombok.Getter;

/** Estado de una novedad mecánica reportada en un viaje: abierta hasta que un mantenimiento la resuelve. */
public enum EstadoNovedad {
    ABIERTA("Abierta"),
    RESUELTA("Resuelta");

    @Getter
    private final String descripcion;

    EstadoNovedad(String descripcion) {
        this.descripcion = descripcion;
    }
}
