package com.lau.api.dominio;

import org.hibernate.envers.Audited;
import com.lau.api.dominio.enums.operacion.BandaMotor;
import com.lau.api.exceptions.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Motor fuera de borda (dos por embarcación: uno a babor y otro a estribor). Cada motor lleva su
 * propio horómetro y su propio intervalo de servicio periódico (100 h por defecto). En la interfaz
 * se identifica por su banda («Motor babor»); el serial solo se muestra donde es pertinente.
 */

@Getter
@Entity
@Audited
@Table(name = "motor", uniqueConstraints = @UniqueConstraint(columnNames = {"embarcacion_id", "banda"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Motor extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "embarcacion_id", nullable = false)
    private Embarcacion embarcacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BandaMotor banda;

    @Column(nullable = false, length = 40)
    private String marca;

    @Column(length = 60)
    private String modelo;

    @Column(nullable = false, unique = true, length = 60)
    private String serial;

    @Column(name = "potencia_hp", nullable = false)
    private int potenciaHp;
    
    @Column(name = "horometro_actual", nullable = false, precision = 10, scale = 1)
    private BigDecimal horometroActual;

    @Column(name = "intervalo_servicio_horas", nullable = false)
    private int intervaloServicioHoras;

    Motor(Embarcacion embarcacion, BandaMotor banda, String marca, String modelo, String serial, int potenciaHp) {
        this.embarcacion = embarcacion;
        this.banda = banda;
        this.marca = marca;
        this.modelo = modelo;
        this.serial = serial;
        this.potenciaHp = potenciaHp;
        this.horometroActual = BigDecimal.ZERO;
        this.intervaloServicioHoras = 100;
    }

    /**
     * Registra una lectura del horómetro. Hoy la hace el mantenimiento o un ajuste manual;
     * cuando exista la bitácora (4.1), cada viaje la actualizará.
     */
    public void registrarLectura(BigDecimal lectura) {
//        if (lectura.compareTo(horometroActual) < 0) {
//            throw new BusinessException("La lectura del horómetro (" + lectura
//                    + ") no puede ser menor que la actual (" + horometroActual + ") del " + nombre().toLowerCase());
//        }
        this.horometroActual = lectura;
    }

    /**
     * Para mantenimientos: se permite registrar intervenciones pasadas (lectura menor), pero si
     * la lectura es mayor que la actual, el horómetro del motor avanza.
     */
    public void actualizarSiEsMayor(BigDecimal lectura) {
        if (lectura.compareTo(horometroActual) > 0) {
            this.horometroActual = lectura;
        }
    }

    /**
     * Corrección de una lectura mal digitada en el zarpe de un viaje: si el motor aún conserva esa lectura
     * (no se ha registrado otra después), toma el valor corregido, aunque sea menor. Si el horómetro ya se
     * ajustó por otro lado, solo avanza cuando el valor corregido es mayor.
     */
    void corregirLectura(BigDecimal equivocada, BigDecimal corregida) {
        if (horometroActual.compareTo(equivocada) == 0) {
            this.horometroActual = corregida;
        } else {
            actualizarSiEsMayor(corregida);
        }
    }

    /** «Motor babor» / «Motor estribor»: como se nombra el motor en mensajes e interfaz. */
    public String nombre() {
        return "Motor " + banda.getDescripcion().toLowerCase();
    }

    public BigDecimal proximoServicioDesde(BigDecimal horometroServicio) {
        return horometroServicio.add(BigDecimal.valueOf(intervaloServicioHoras));
    }
}
