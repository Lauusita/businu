package com.lau.api.dominio;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.Audited;

/**
 * Pasajeros que bajan en una parada intermedia (bitácora del viaje). Con él, la ocupación de cada tramo
 * refleja lo que realmente pasó y no solo los destinos declarados al abordar: si en Rancho Grande
 * suben 30 y en Centro Calle 22 bajan 15, pueden subir otros 15 aunque al abordar se hubiera
 * declarado otro destino. Se crea con {@link Operacion#registrarDesembarque}.
 */
@Getter
@Entity
@Audited
@Table(name = "desembarques")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Desembarque extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operacion_id", nullable = false)
    private Operacion operacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Embarcaderos embarcadero;

    @Column(nullable = false)
    private int cantidad;

    /** De los que bajan, cuántos llevan bicicleta (liberan puestos del apoya bicicletas). */
    @Column(name = "con_bicicleta", nullable = false)
    private int conBicicleta;

    /** De los que bajan, cuántos son niños cargados en brazos (no liberan puesto). */
    @Column(name = "en_brazos", nullable = false)
    private int enBrazos;

    /** Momento de captura en el dispositivo. La hora del servidor queda en creado_en. */
    @Column(name = "fecha_hora", nullable = false)
    private Instant fechaHora;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrado_por_id", nullable = false)
    private Personal registradoPor;

    Desembarque(Operacion operacion, Embarcaderos embarcadero, int cantidad, int conBicicleta, int enBrazos,
                Instant fechaHora, Personal registradoPor) {
        this.enBrazos = enBrazos;
        this.operacion = operacion;
        this.embarcadero = embarcadero;
        this.cantidad = cantidad;
        this.conBicicleta = conBicicleta;
        this.fechaHora = fechaHora;
        this.registradoPor = registradoPor;
    }
}
