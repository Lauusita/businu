package com.lau.api.dominio;

import com.lau.api.exceptions.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Horómetro de un motor en un viaje (§4.5, R37): lectura al zarpar y al terminar.
 * Las horas de motor del viaje son la diferencia. Tabla operacion_horometros.
 */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LecturaHorometro {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "motor_id", nullable = false)
    private Motor motor;

    @Column(name = "lectura_inicial", nullable = false, precision = 10, scale = 1)
    private BigDecimal lecturaInicial;

    /** Null mientras el viaje no termina o si no se registró la lectura final. */
    @Column(name = "lectura_final", precision = 10, scale = 1)
    private BigDecimal lecturaFinal;

    /** Horómetro del motor antes de este zarpe; null en viajes registrados antes de guardarlo. */
    @Column(name = "horometro_previo", precision = 10, scale = 1)
    private BigDecimal horometroPrevio;

    LecturaHorometro(Motor motor, BigDecimal lecturaInicial, BigDecimal horometroPrevio) {
        this.motor = motor;
        this.lecturaInicial = lecturaInicial;
        this.horometroPrevio = horometroPrevio;
    }

    /**
     * Corrige la lectura inicial mal digitada. No puede quedar por debajo del horómetro que tenía el motor
     * antes del zarpe ({@code piso}). Si el motor sigue con la lectura equivocada, se le corrige también.
     */
    void corregirInicial(BigDecimal nueva, BigDecimal piso) {
        if (lecturaFinal != null) {
            throw new BusinessException("El viaje ya tiene la lectura final del " + motor.nombre().toLowerCase());
        }
        if (piso != null && nueva.compareTo(piso) < 0) {
            throw new BusinessException("La lectura inicial del " + motor.nombre().toLowerCase() + " (" + nueva
                    + ") no puede ser menor que la que tenía el motor antes del zarpe (" + piso + ")");
        }
        motor.corregirLectura(lecturaInicial, nueva);
        this.lecturaInicial = nueva;
    }

    /** Al anular el viaje: el motor vuelve al horómetro que tenía antes del zarpe. */
    void revertirEnMotor(BigDecimal piso) {
        if (piso != null) {
            motor.corregirLectura(lecturaInicial, piso);
        }
    }

    void registrarFinal(BigDecimal lectura) {
        if (lectura.compareTo(lecturaInicial) < 0) {
            throw new BusinessException("La lectura final del horómetro del " + motor.nombre().toLowerCase() + " ("
                    + lectura + ") no puede ser menor que la inicial (" + lecturaInicial + ")");
        }
        this.lecturaFinal = lectura;
    }

    /** Horas de motor del viaje; null si falta la lectura final. */
    public BigDecimal horas() {
        return lecturaFinal == null ? null : lecturaFinal.subtract(lecturaInicial);
    }
}
