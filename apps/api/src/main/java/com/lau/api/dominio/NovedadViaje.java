package com.lau.api.dominio;

import com.lau.api.dominio.enums.operacion.CondicionesMecanicas;
import com.lau.api.dominio.enums.operacion.EstadoNovedad;
import com.lau.api.dominio.enums.seguimiento.Severidad;
import com.lau.api.exceptions.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Novedad mecánica reportada en la bitácora de un viaje, con su seguimiento: queda ABIERTA hasta que un
 * mantenimiento de la misma embarcación la resuelve (fecha de la intervención y referencia al mantenimiento).
 *
 * <p>Tiene id propio para poder señalarla desde el mantenimiento, aunque se guarde como elemento de la
 * operación (tabla operacion_condiciones_mecanicas).
 */
@Getter
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NovedadViaje {

    @Column(nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private CondicionesMecanicas condicion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Severidad severidad;

    @Column(nullable = false, columnDefinition = "text")
    private String detalle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoNovedad estado = EstadoNovedad.ABIERTA;

    /** Fecha de la intervención que la resolvió. */
    @Column(name = "fecha_resolucion")
    private Instant fechaResolucion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mantenimiento_id")
    private Mantenimiento mantenimiento;

    NovedadViaje(NovedadMecanica n) {
        this.id = UUID.randomUUID();
        this.condicion = n.getCondicion();
        this.severidad = n.getSeveridad();
        this.detalle = n.getDetalle();
    }

    /** Misma novedad reportada otra vez al actualizar la bitácora (OTRA se distingue por su detalle). */
    boolean esLaMisma(NovedadMecanica n) {
        return condicion == n.getCondicion()
                && (condicion != CondicionesMecanicas.OTRA || detalle.equalsIgnoreCase(n.getDetalle()));
    }

    /** Al actualizar la bitácora se conservan id y estado; solo cambian severidad y detalle. */
    void actualizar(NovedadMecanica n) {
        this.severidad = n.getSeveridad();
        this.detalle = n.getDetalle();
    }

    void resolver(Mantenimiento m, Instant fecha) {
        if (estado == EstadoNovedad.RESUELTA) {
            throw new BusinessException("La novedad «" + condicion.getDescripcion() + "» ya fue resuelta");
        }
        this.estado = EstadoNovedad.RESUELTA;
        this.mantenimiento = m;
        this.fechaResolucion = fecha;
    }

    public boolean abierta() {
        return estado == EstadoNovedad.ABIERTA;
    }
}
