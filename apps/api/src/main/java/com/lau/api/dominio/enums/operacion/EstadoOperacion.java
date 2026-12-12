package com.lau.api.dominio.enums.operacion;

import lombok.Getter;

public enum EstadoOperacion {
    /** Viaje agendado: solo tiene embarcación, recorrido y hora. Se completa al zarpar (pasa a EN_CURSO). */
    PROGRAMADO("Programado"),
    EN_CURSO("En curso"),
    FINALIZADA("Finalizada"),
    SUSPENDIDA("Suspendida");


    @Getter
    private final String descripcion;
    EstadoOperacion(String descripcion) {
        this.descripcion = descripcion;
    }
}
