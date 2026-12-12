package com.lau.api.dominio;

import org.hibernate.envers.Audited;
import com.lau.api.dominio.enums.operacion.Embarcaderos;
import com.lau.api.dominio.enums.pasajeros.GrupoEtario;
import com.lau.api.dominio.enums.pasajeros.MotivoViaje;
import com.lau.api.dominio.enums.pasajeros.Sexo;
import com.lau.api.dominio.enums.pasajeros.TipoDiscapacidad;
import com.lau.api.exceptions.BusinessException;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Usuarios que abordan en un embarcadero durante una operación (§4.2). Solo se registra al subir:
 * el total del viaje es la suma de los abordajes en todos los embarcaderos del recorrido.
 *
 * <p>Ej.: en Rancho Grande abordan 30 → sexo {FEMENINO: 20, MASCULINO: 10},
 * grupo etario {...}, destino {CENTRO_CALLE_22: 8, CENTRO_VERDE: 22}. Cada distribución suma 30.
 * Aparte, y sin tener que sumar 30: cuántos suben con bicicleta y cuántos con discapacidad, por tipo.
 */
@Getter
@Entity
@Audited
@Table(name = "usuarios")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Usuario extends BaseEntity {

    /** Momento de captura en el dispositivo. La hora del servidor queda en creado_en. */
    @Column(name = "fecha_hora", nullable = false)
    private Instant fechaHora;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operacion_id", nullable = false)
    private Operacion operacion;

    /** Embarcadero donde abordaron (donde está el taquillero). */
    @Enumerated(EnumType.STRING)
    @Column(name = "embarcadero_abordaje", nullable = false, length = 30)
    private Embarcaderos embarcaderoAbordaje;

    @Column(name = "usuarios_transportados", nullable = false)
    private int usuariosTransportados;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuarios_sexo", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "sexo", length = 12)
    @Column(name = "cantidad", nullable = false)
    private Map<Sexo, Integer> porSexo = new EnumMap<>(Sexo.class);

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuarios_grupo_etario", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "grupo_etario", length = 20)
    @Column(name = "cantidad", nullable = false)
    private Map<GrupoEtario, Integer> porGrupoEtario = new EnumMap<>(GrupoEtario.class);

    /**
     * Motivo de viaje: estudio, trabajo, turismo o movilidad. Suma el total del abordaje; vacío solo en los
     * abordajes registrados antes de que se pidiera el motivo.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuarios_motivo_viaje", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "motivo_viaje", length = 20)
    @Column(name = "cantidad", nullable = false)
    private Map<MotivoViaje, Integer> porMotivoViaje = new EnumMap<>(MotivoViaje.class);

    /** Destino declarado al abordar. Ej.: {CENTRO_CALLE_22: 8, CENTRO_VERDE: 22}. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuarios_destino", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "embarcadero_destino", length = 30)
    @Column(name = "cantidad", nullable = false)
    private Map<Embarcaderos, Integer> porDestino = new EnumMap<>(Embarcaderos.class);

    /**
     * Niños de meses hasta 2 años que viajan cargados en brazos. Son usuarios transportados (cuentan en el
     * total, el sexo, el grupo etario y el destino) pero no ocupan puesto: no cuentan para la capacidad.
     */
    @Column(name = "en_brazos", nullable = false)
    private int enBrazos;

    /** Cuántos de los usuarios del abordaje suben con bicicleta (usan el apoya bicicletas). */
    @Column(name = "con_bicicleta", nullable = false)
    private int conBicicleta;

    /**
     * Usuarios con discapacidad por tipo. Es un subconjunto del abordaje (no tiene que sumar el total):
     * cada persona se cuenta una vez. Vacío si no subió ninguna.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usuarios_discapacidad", joinColumns = @JoinColumn(name = "usuario_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "tipo_discapacidad", length = 30)
    @Column(name = "cantidad", nullable = false)
    private Map<TipoDiscapacidad, Integer> porDiscapacidad = new EnumMap<>(TipoDiscapacidad.class);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrado_por_id", nullable = false)
    private Personal registradoPor;

    public Usuario(Instant fechaHora, Operacion operacion, Embarcaderos embarcaderoAbordaje,
                   int usuariosTransportados, Personal registradoPor) {
        if (usuariosTransportados <= 0) {
            throw new BusinessException("Debe haber al menos un usuario");
        }
        if (!operacion.admiteAbordajeEn(embarcaderoAbordaje)) {
            throw new BusinessException("No se puede abordar en " + embarcaderoAbordaje + " en esta operación");
        }
        this.fechaHora = fechaHora;
        this.operacion = operacion;
        this.embarcaderoAbordaje = embarcaderoAbordaje;
        this.usuariosTransportados = usuariosTransportados;
        this.registradoPor = registradoPor;
        operacion.agregarUsuario(this);
    }

    public void registrarSexo(Sexo sexo, int cantidad) {
        actualizar(porSexo, sexo, cantidad);
    }

    public void registrarGrupoEtario(GrupoEtario grupo, int cantidad) {
        actualizar(porGrupoEtario, grupo, cantidad);
    }

    public void registrarMotivoViaje(MotivoViaje motivo, int cantidad) {
        actualizar(porMotivoViaje, motivo, cantidad);
    }

    public void registrarDestino(Embarcaderos destino, int cantidad) {
        if (cantidad > 0 && !operacion.esDestinoValido(embarcaderoAbordaje, destino)) {
            throw new BusinessException("Desde " + embarcaderoAbordaje + " no se puede ir a " + destino
                    + " en el sentido de esta operación");
        }
        actualizar(porDestino, destino, cantidad);
    }

    /** Usuarios que suben con bicicleta: no pueden ser más que los del abordaje. */
    public void registrarBicicletas(int cantidad) {
        if (cantidad < 0) {
            throw new BusinessException("La cantidad de usuarios con bicicleta no puede ser negativa");
        }
        if (cantidad > usuariosTransportados) {
            throw new BusinessException("Hay " + cantidad + " usuarios con bicicleta y el abordaje es de "
                    + usuariosTransportados);
        }
        this.conBicicleta = cantidad;
    }

    /** Niños hasta 2 años cargados en brazos (subconjunto de primera infancia). */
    public void registrarEnBrazos(int cantidad) {
        if (cantidad < 0) {
            throw new BusinessException("La cantidad de niños en brazos no puede ser negativa");
        }
        this.enBrazos = cantidad;
    }

    /** Puestos que ocupa el abordaje: los niños en brazos no ocupan puesto. */
    public int puestos() {
        return usuariosTransportados - enBrazos;
    }

    public void registrarDiscapacidad(TipoDiscapacidad tipo, int cantidad) {
        actualizar(porDiscapacidad, tipo, cantidad);
    }

    public int totalConDiscapacidad() {
        return porDiscapacidad.values().stream().mapToInt(Integer::intValue).sum();
    }

    public Map<TipoDiscapacidad, Integer> getPorDiscapacidad() {
        return Collections.unmodifiableMap(porDiscapacidad);
    }

    public Map<Sexo, Integer> getPorSexo() {
        return Collections.unmodifiableMap(porSexo);
    }

    public Map<GrupoEtario, Integer> getPorGrupoEtario() {
        return Collections.unmodifiableMap(porGrupoEtario);
    }

    public Map<MotivoViaje, Integer> getPorMotivoViaje() {
        return Collections.unmodifiableMap(porMotivoViaje);
    }

    public Map<Embarcaderos, Integer> getPorDestino() {
        return Collections.unmodifiableMap(porDestino);
    }

    @PrePersist
    @PreUpdate
    void validar() {
        exigirSuma("sexo", porSexo);
        exigirSuma("grupo etario", porGrupoEtario);
        exigirSuma("destino", porDestino);
        if (!porMotivoViaje.isEmpty()) {      // los abordajes anteriores al motivo de viaje no lo tienen
            exigirSuma("motivo de viaje", porMotivoViaje);
        }
        if (totalConDiscapacidad() > usuariosTransportados) {
            throw new BusinessException("Hay " + totalConDiscapacidad() + " usuarios con discapacidad y el abordaje es de "
                    + usuariosTransportados + " (cada persona se cuenta una sola vez)");
        }
        int primeraInfancia = porGrupoEtario.getOrDefault(GrupoEtario.PRIMERA_INFANCIA, 0);
        if (enBrazos > primeraInfancia) {
            throw new BusinessException("Hay " + enBrazos + " niño(s) en brazos y solo " + primeraInfancia
                    + " usuario(s) de primera infancia (0 a 5 años) en el abordaje");
        }
        if (enBrazos > puestos()) {
            throw new BusinessException("Cada niño en brazos debe ir cargado por otro pasajero: hay " + enBrazos
                    + " niño(s) en brazos y " + puestos() + " pasajero(s) que ocupan puesto");
        }
        if (conBicicleta > usuariosTransportados) {
            throw new BusinessException("Hay más usuarios con bicicleta que usuarios en el abordaje");
        }
    }

    private static <K> void actualizar(Map<K, Integer> distribucion, K clave, int cantidad) {
        if (cantidad < 0) {
            throw new BusinessException("La cantidad no puede ser negativa");
        }
        if (cantidad == 0) {
            distribucion.remove(clave);
        } else {
            distribucion.put(clave, cantidad);
        }
    }

    private void exigirSuma(String nombre, Map<?, Integer> distribucion) {
        int suma = distribucion.values().stream().mapToInt(Integer::intValue).sum();
        if (suma != usuariosTransportados) {
            throw new BusinessException("La distribución por " + nombre + " suma " + suma
                    + " y debe sumar " + usuariosTransportados + " usuarios");
        }
    }
}