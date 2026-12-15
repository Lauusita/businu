package com.lau.api.dominio;

import com.lau.api.dominio.enums.operacion.BandaMotor;
import org.hibernate.envers.Audited;
import com.lau.api.dominio.enums.operacion.Embarcaciones;
import com.lau.api.dominio.enums.operacion.EstadoEmbarcacion;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Entity
@Audited
@Table(name = "embarcacion")
@NoArgsConstructor(access = AccessLevel.PUBLIC)
public class Embarcacion extends BaseEntity {
    @Column(name = "numero_identificador_construccion")
    private String nic;

    @Column(nullable = false, unique = true, length = 40)
    private String patente;

    // BETANCÍ Y YAPEL
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 60)
    private Embarcaciones nombre;

    /** Puestos autorizados para pasajeros. Los niños cargados en brazos no ocupan puesto. */
    public static final int CAPACIDAD_MAXIMA_PASAJEROS = 36;

    @Column(name = "capacidad_pasajeros", nullable = false)
    private int capacidadPasajeros;

    /** Puestos del apoya bicicletas (acceso por la entrada trasera). */
    @Setter
    @Column(name = "capacidad_bicicletas", nullable = false)
    private int capacidadBicicletas = 8;

    @Setter
    @Column(length = 100)
    private String constructor;

    @Setter
    @Column(name = "anio_construccion", nullable = false)
    private int anioConstruccion;

    /** Histórico: el estado vigente se deriva de las suspensiones (EmbarcacionMapper.estado). */
    @Setter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoEmbarcacion estado;

    /** Horas de operación diarias proyectadas: 6 recorridos de 1 hora, lunes a viernes. */
    @Column(name = "horas_operacion_dia", nullable = false, precision = 4, scale = 1)
    private BigDecimal horasOperacionDia;

    @OneToMany(mappedBy = "embarcacion", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Motor> motores = new ArrayList<>();

    public Motor agregarMotor(BandaMotor banda, String marca, String modelo, String serial, int potenciaHp) {
        if (motores.stream().anyMatch(m -> m.getBanda() == banda)) {
            throw new com.lau.api.exceptions.BusinessException("La embarcación " + nombre
                    + " ya tiene un motor a " + banda.getDescripcion().toLowerCase());
        }
        Motor motor = new Motor(this, banda, marca, modelo, serial, potenciaHp);
        motores.add(motor);
        return motor;
    }

    public Embarcacion(String patente, Embarcaciones nombre, int capacidadPasajeros) {
        if (capacidadPasajeros < 1 || capacidadPasajeros > CAPACIDAD_MAXIMA_PASAJEROS) {
            throw new com.lau.api.exceptions.BusinessException("La capacidad de pasajeros debe estar entre 1 y "
                    + CAPACIDAD_MAXIMA_PASAJEROS + " puestos");
        }
        this.patente = patente;
        this.nombre = nombre;
        this.capacidadPasajeros = capacidadPasajeros;
        this.estado = EstadoEmbarcacion.OPERATIVA;
        this.horasOperacionDia = new BigDecimal("6.0");
    }

}