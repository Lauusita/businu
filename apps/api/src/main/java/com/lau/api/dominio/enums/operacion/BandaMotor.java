package com.lau.api.dominio.enums.operacion;

import lombok.Getter;

/** Ubicación del motor fuera de borda en la embarcación: cada una lleva uno a babor y otro a estribor. */
@Getter
public enum BandaMotor {
    BABOR("Babor"),
    ESTRIBOR("Estribor");

    private final String descripcion;

    BandaMotor(String descripcion) {
        this.descripcion = descripcion;
    }
}
