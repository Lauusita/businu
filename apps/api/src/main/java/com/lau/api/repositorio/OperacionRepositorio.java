package com.lau.api.repositorio;

import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.enums.operacion.EstadoNovedad;
import com.lau.api.dominio.enums.operacion.EstadoOperacion;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OperacionRepositorio extends JpaRepository<Operacion, UUID>, JpaSpecificationExecutor<Operacion> {

    boolean existsByEmbarcacionIdAndEstado(UUID embarcacionId, EstadoOperacion estado);

    List<Operacion> findByEstadoOrderByFechaHoraInicio(EstadoOperacion estado);

    /** Viajes de la embarcación que zarpan (o están programados) dentro de un intervalo. */
    List<Operacion> findByEmbarcacionIdAndFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThan(
            UUID embarcacionId, Instant desde, Instant hasta);

    boolean existsByEstadoAndTripulacion_IdIn(EstadoOperacion estado, Collection<UUID> personalIds);

    /** Igual, sin contar la propia operación (zarpe de un viaje programado, que ya existe). */
    boolean existsByEstadoAndTripulacion_IdInAndIdNot(EstadoOperacion estado, Collection<UUID> personalIds, UUID id);

    /** Último viaje cerrado de la embarcación antes de un momento (cargues de combustible, R16). */
    Optional<Operacion> findFirstByEmbarcacionIdAndFechaHoraFinLessThanEqualOrderByFechaHoraFinDesc(
            UUID embarcacionId, Instant hasta);

    /** Viajes cerrados de la embarcación en un periodo (consumo entre tanques llenos, R37). */
    List<Operacion> findByEmbarcacionIdAndEstadoInAndFechaHoraInicioGreaterThanAndFechaHoraInicioLessThan(
            UUID embarcacionId, Collection<EstadoOperacion> estados, Instant desde, Instant hasta);

    /**
     * Zarpe con algo que contar en la hoja de vida: condiciones mecánicas, novedades escritas, viaje
     * suspendido o verificación previa con algún punto no conforme.
     */
    String CON_NOVEDADES = """
            o.embarcacion.id = :embarcacionId and (
                size(o.condicionesMecanicas) > 0
                or o.novedades <> 'Sin novedades'
                or o.estado = :suspendida
                or o.verificacion.aceiteMotor = false or o.verificacion.combustible = false
                or o.verificacion.sistemaDireccion = false or o.verificacion.bombaAchique = false
                or o.verificacion.lucesNavegacion = false or o.verificacion.chalecosSalvavidas = false
                or o.verificacion.radioComunicacion = false)
            """;

    @Query("select o from Operacion o where " + CON_NOVEDADES + " order by o.fechaHoraInicio desc")
    List<Operacion> zarpesConNovedades(@Param("embarcacionId") UUID embarcacionId,
                                       @Param("suspendida") EstadoOperacion suspendida, Pageable pagina);

    @Query("select count(o) from Operacion o where " + CON_NOVEDADES)
    long contarZarpesConNovedades(@Param("embarcacionId") UUID embarcacionId,
                                  @Param("suspendida") EstadoOperacion suspendida);

    /** Viajes de la embarcación con novedades mecánicas en el estado indicado (las abiertas, para el mantenimiento). */
    @Query("""
            select distinct o from Operacion o join o.condicionesMecanicas n
            where o.embarcacion.id = :embarcacionId and n.estado = :estado
            order by o.fechaHoraInicio desc""")
    List<Operacion> conNovedadesEn(@Param("embarcacionId") UUID embarcacionId,
                                   @Param("estado") EstadoNovedad estado);

    /** Viajes que contienen alguna de las novedades indicadas. */
    @Query("select distinct o from Operacion o join o.condicionesMecanicas n where n.id in :ids")
    List<Operacion> conNovedades(@Param("ids") Collection<UUID> ids);

    /** Viajes con novedades resueltas por un mantenimiento. */
    @Query("""
            select distinct o from Operacion o join o.condicionesMecanicas n
            where n.mantenimiento.id = :mantenimientoId order by o.fechaHoraInicio""")
    List<Operacion> conNovedadesResueltasPor(@Param("mantenimientoId") UUID mantenimientoId);

    /** Totales de la bitácora de una embarcación para la hoja de vida. */
    interface TotalesZarpes {
        Number getTotal();
        Number getFinalizados();
        Number getSuspendidos();
        Number getEnCurso();
        Number getHorasNavegacion();
        Number getHorasMotor();
        Number getPasajeros();
        Instant getUltimoZarpe();
    }

    @Query(nativeQuery = true, value = """
            SELECT count(*) AS "total",
                   count(*) FILTER (WHERE o.estado = 'FINALIZADA') AS "finalizados",
                   count(*) FILTER (WHERE o.estado = 'SUSPENDIDA') AS "suspendidos",
                   count(*) FILTER (WHERE o.estado = 'EN_CURSO') AS "enCurso",
                   coalesce(round(CAST(sum(extract(epoch FROM (o.fecha_hora_fin - o.fecha_hora_inicio))) / 3600.0 AS numeric), 2), 0) AS "horasNavegacion",
                   (SELECT coalesce(sum(h.lectura_final - h.lectura_inicial), 0) FROM operacion_horometros h
                      JOIN operaciones o2 ON o2.id = h.operacion_id
                     WHERE o2.embarcacion_id = :embarcacionId AND h.lectura_final IS NOT NULL) AS "horasMotor",
                   (SELECT coalesce(sum(u.usuarios_transportados), 0) FROM usuarios u
                      JOIN operaciones o3 ON o3.id = u.operacion_id
                     WHERE o3.embarcacion_id = :embarcacionId) AS "pasajeros",
                   max(o.fecha_hora_inicio) AS "ultimoZarpe"
              FROM operaciones o
             WHERE o.embarcacion_id = :embarcacionId AND o.estado <> 'PROGRAMADO'
            """)
    TotalesZarpes totalesZarpes(@Param("embarcacionId") UUID embarcacionId);

    /** Última lectura final de cada motor en otros viajes: piso para corregir el horómetro de un viaje en curso. */
    @Query(nativeQuery = true, value = """
            SELECT h.motor_id AS motor, max(h.lectura_final) AS lectura
            FROM operacion_horometros h
            WHERE h.operacion_id <> :operacionId AND h.lectura_final IS NOT NULL AND h.motor_id IN (:motores)
            GROUP BY h.motor_id""")
    List<Object[]> ultimasLecturasFinales(@Param("operacionId") UUID operacionId,
                                          @Param("motores") Collection<UUID> motores);
}
