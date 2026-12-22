package com.lau.api.dominio;

import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import com.lau.api.dominio.enums.operacion.*;
import com.lau.api.dominio.enums.personal.Rol;
import com.lau.api.exceptions.BusinessException;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Zarpe de una embarcación: bitácora de viaje (§4.1 del anexo). Una operación tiene varios
 * registros de usuarios transportados (uno por cada origen/destino de pasajeros).
 */
@Getter
@Entity
@Audited
@Table(name = "operaciones", indexes = @Index(name = "ix_operaciones_inicio", columnList = "fecha_hora_inicio"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Operacion extends BaseEntity {

    public static final String SIN_NOVEDADES = "Sin novedades";
    public static final String SIN_OBSERVACIONES = "Sin observaciones";
    public static final String NO_APLICA = "No aplica";

    private static final java.time.format.DateTimeFormatter HORA =
            java.time.format.DateTimeFormatter.ofPattern("d/MM h:mm a", Locale.forLanguageTag("es-CO"))
                    .withZone(java.time.ZoneId.of("America/Bogota"));

    private static final java.time.format.DateTimeFormatter FORMATO_CODIGO =
            java.time.format.DateTimeFormatter.ofPattern("ddMM-HHmm").withZone(java.time.ZoneId.of("America/Bogota"));

    /**
     * Número legible del viaje: inicial de la embarcación + día y mes + hora y minuto del zarpe (hora de
     * Colombia), p. ej. «B-0812-0630» = Betanci, 8 de diciembre, 6:30 a. m. Una embarcación no puede
     * zarpar dos veces en el mismo minuto, así que identifica el viaje sin depender del UUID.
     */
    public String codigo() {
        return embarcacion.getNombre().name().charAt(0) + "-" + FORMATO_CODIGO.format(fechaHoraInicio);
    }

    @Column(nullable = false, columnDefinition = "text")
    private String novedades = SIN_NOVEDADES;

    @Column(nullable = false, columnDefinition = "text")
    private String observaciones = SIN_OBSERVACIONES;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "embarcacion_id", nullable = false)
    private Embarcacion embarcacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "embarcadero_origen", nullable = false, length = 30)
    private Embarcaderos embarcaderoOrigen;

    @Enumerated(EnumType.STRING)
    @Column(name = "embarcadero_destino", nullable = false, length = 30)
    private Embarcaderos embarcaderoDestino;

    @Column(name = "fecha_hora_inicio", nullable = false)
    private Instant fechaHoraInicio;

    @Column(name = "fecha_hora_fin")
    private Instant fechaHoraFin;

    /** Hora agendada cuando el viaje se programó con anticipación; null si se registró directamente el zarpe. */
    @Column(name = "fecha_hora_programada")
    private Instant fechaHoraProgramada;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoOperacion estado;

    // ---- Antes de zarpar (null mientras el viaje está PROGRAMADO) ----

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nave", length = 10)
    private EstadoNave estadoNave;

    @Embedded
    private VerificacionPrevia verificacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "condicion_climatica", length = 30)
    private CondicionClimatica condicionClimatica;

    @Enumerated(EnumType.STRING)
    @Column(name = "nivel_rio", length = 10)
    private NivelRio nivelRio;

    @Column(name = "cargue_combustible", nullable = false)
    private boolean cargueCombustible;

    /** Novedades mecánicas del viaje, cada una abierta o resuelta por un mantenimiento. Vacía = sin novedad. */
    @NotAudited   // R5: Envers no soporta bien listas de embebidos; el cambio queda como revisión del registro dueño
    @ElementCollection
    @CollectionTable(name = "operacion_condiciones_mecanicas", joinColumns = @JoinColumn(name = "operacion_id"))
    private List<NovedadViaje> condicionesMecanicas = new ArrayList<>();

    @Column(name = "justificacion_verificacion", nullable = false, columnDefinition = "text")
    private String justificacionVerificacion = NO_APLICA;

    @ManyToMany
    @JoinTable(name = "operacion_tripulacion",
            joinColumns = @JoinColumn(name = "operacion_id"),
            inverseJoinColumns = @JoinColumn(name = "personal_id"))
    private Set<Personal> tripulacion = new HashSet<>();

    // ---- Durante y al finalizar ----

    @NotAudited   // R5: Envers no soporta bien listas de embebidos; el cambio queda como revisión del registro dueño
    @ElementCollection
    @CollectionTable(name = "operacion_paradas", joinColumns = @JoinColumn(name = "operacion_id"))
    @OrderColumn(name = "orden")
    private List<Parada> paradas = new ArrayList<>();

    /** Texto del motivo (se conserva para compatibilidad); la causa tipificada está en motivo. */
    @Column(name = "motivo_suspension", columnDefinition = "text")
    private String motivoSuspension;

    /** Causa tipificada de la suspensión (R48). Null si el viaje no fue suspendido. */
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "causa", column = @Column(name = "causa_suspension", length = 40)),
            @AttributeOverride(name = "detalle", column = @Column(name = "detalle_suspension", columnDefinition = "text")),
            @AttributeOverride(name = "autoridad", column = @Column(name = "autoridad_suspension", length = 150))
    })
    private MotivoSuspension motivo;

    /** Horómetro de cada motor al zarpar y al terminar (R37). */
    @NotAudited   // R5: Envers no soporta bien listas de embebidos; el cambio queda como revisión del registro dueño
    @ElementCollection
    @CollectionTable(name = "operacion_horometros", joinColumns = @JoinColumn(name = "operacion_id"))
    private List<LecturaHorometro> lecturasHorometro = new ArrayList<>();

    /** Abastecimientos hechos antes del zarpe y asociados a este viaje (§4.1, R16). */
    @OneToMany(mappedBy = "operacion")
    private List<AbastecimientoCombustible> abastecimientos = new ArrayList<>();

    /** Campo heredado: una sola lectura sin indicar el motor. Las lecturas por motor están en lecturasHorometro. */
    @Column(name = "horometro_final", precision = 10, scale = 1)
    private BigDecimal horometroFinal;

    @OneToMany(mappedBy = "operacion")
    private List<Usuario> usuarios = new ArrayList<>();

    /** Pasajeros que bajaron en paradas intermedias (bitácora). */
    @OneToMany(mappedBy = "operacion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("fechaHora")
    private List<Desembarque> desembarques = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrado_por_id", nullable = false)
    private Personal registradoPor;

    /** Zarpe registrado directamente (sin programación previa). */
    public Operacion(Embarcacion embarcacion, Embarcaderos origen, Embarcaderos destino, Instant inicio,
                     EstadoNave estadoNave, VerificacionPrevia verificacion, String justificacionVerificacion,
                     CondicionClimatica clima, NivelRio nivelRio, List<NovedadMecanica> condicionesMecanicas,
                     Personal registradoPor) {
        this(embarcacion, origen, destino, inicio, registradoPor);
        zarpar(inicio, estadoNave, verificacion, justificacionVerificacion, clima, nivelRio, condicionesMecanicas);
    }

    private Operacion(Embarcacion embarcacion, Embarcaderos origen, Embarcaderos destino, Instant inicio,
                      Personal registradoPor) {
        if (origen == null || destino == null || origen == destino) {
            throw new BusinessException("El embarcadero de origen y el de destino deben ser distintos");
        }
        this.embarcacion = embarcacion;
        this.embarcaderoOrigen = origen;
        this.embarcaderoDestino = destino;
        this.fechaHoraInicio = inicio;
        this.registradoPor = registradoPor;
        this.cargueCombustible = false;
    }

    /**
     * Viaje agendado con anticipación: solo se asigna la embarcación, el recorrido y la hora. Pasajeros,
     * novedades y tripulación se registran cuando llegue la hora del zarpe ({@link #zarpar}).
     */
    public static Operacion programar(Embarcacion embarcacion, Embarcaderos origen, Embarcaderos destino,
                                      Instant hora, Personal programadoPor) {
        Operacion op = new Operacion(embarcacion, origen, destino, hora, programadoPor);
        op.fechaHoraProgramada = hora;
        op.estado = EstadoOperacion.PROGRAMADO;
        return op;
    }

    /** Cambia la embarcación, el recorrido o la hora de un viaje que aún no ha zarpado. Null = sin cambio. */
    public void reprogramar(Embarcacion embarcacion, Embarcaderos origen, Embarcaderos destino, Instant hora) {
        exigirProgramado();
        Embarcaderos o = origen != null ? origen : embarcaderoOrigen;
        Embarcaderos d = destino != null ? destino : embarcaderoDestino;
        if (o == d) {
            throw new BusinessException("El embarcadero de origen y el de destino deben ser distintos");
        }
        if (embarcacion != null) this.embarcacion = embarcacion;
        this.embarcaderoOrigen = o;
        this.embarcaderoDestino = d;
        if (hora != null) {
            this.fechaHoraInicio = hora;
            this.fechaHoraProgramada = hora;
        }
    }

    /**
     * Abre la bitácora: condiciones antes de zarpar y verificación previa. Para un viaje programado, el
     * zarpe real puede ser a una hora distinta de la agendada (queda en fechaHoraProgramada).
     */
    public void zarpar(Instant inicio, EstadoNave estadoNave, VerificacionPrevia verificacion,
                       String justificacionVerificacion, CondicionClimatica clima, NivelRio nivelRio,
                       List<NovedadMecanica> condicionesMecanicas) {
        if (estado != null && estado != EstadoOperacion.PROGRAMADO) {
            throw new BusinessException("El viaje ya zarpó: está " + estado.getDescripcion().toLowerCase());
        }
        if (estadoNave == EstadoNave.MALO) {
            throw new BusinessException("La embarcación no puede zarpar en estado MALO");
        }
        if (!verificacion.isChalecosSalvavidas()) {
            throw new BusinessException(
                    "No es posible zarpar si la embarcación no cuenta con los chalecos salvavidas requeridos");
        }
        if (!verificacion.todoConforme()
                && (justificacionVerificacion == null || justificacionVerificacion.isBlank())) {
            throw new BusinessException(
                    "Hay puntos de la verificación previa sin cumplir: indique la justificación para zarpar");
        }
        this.fechaHoraInicio = inicio;
        this.estadoNave = estadoNave;
        this.verificacion = verificacion;
        this.justificacionVerificacion = verificacion.todoConforme()
                ? NO_APLICA
                : justificacionVerificacion.trim();
        this.condicionClimatica = clima;
        this.nivelRio = nivelRio;
        this.estado = EstadoOperacion.EN_CURSO;
        reemplazarNovedades(condicionesMecanicas);
        this.paradas.clear();
        this.paradas.add(new Parada(embarcaderoOrigen, null, inicio));
    }

    public boolean esProgramado() {
        return estado == EstadoOperacion.PROGRAMADO;
    }

    /**
     * Pasajeros y novedades se registran desde la hora del zarpe: el viaje debe haber zarpado (no estar
     * programado) y la hora de zarpe no puede ser posterior a ahora.
     */
    public void exigirHoraDelZarpe(Instant ahora) {
        if (estado == EstadoOperacion.PROGRAMADO) {
            throw new BusinessException("El viaje está programado para las " + HORA.format(fechaHoraInicio)
                    + ": los pasajeros y las novedades se registran cuando la embarcación zarpe");
        }
        if (fechaHoraInicio.isAfter(ahora)) {
            throw new BusinessException("El viaje zarpa a las " + HORA.format(fechaHoraInicio)
                    + ": los pasajeros y las novedades se registran a partir de la hora del zarpe");
        }
    }

    /** Actualiza la bitácora mientras el viaje está en curso. Un campo en null no se modifica. */
    public void actualizarBitacora(CondicionClimatica clima, NivelRio nivelRio, String novedades,
                                   String observaciones) {
        exigirEnCurso();
        if (clima != null) this.condicionClimatica = clima;
        if (nivelRio != null) this.nivelRio = nivelRio;
        if (novedades != null) this.novedades = textoOPorDefecto(novedades, SIN_NOVEDADES);
        if (observaciones != null) this.observaciones = textoOPorDefecto(observaciones, SIN_OBSERVACIONES);
    }

    /** Agrega una anotación (corrección, anulación) a las observaciones del viaje. */
    public void anotarObservacion(String anotacion) {
        this.observaciones = SIN_OBSERVACIONES.equals(observaciones) || observaciones == null || observaciones.isBlank()
                ? anotacion
                : observaciones + "\n" + anotacion;
    }

    /** Reemplaza las novedades mecánicas reportadas. Lista vacía = sin novedad. */
    public void registrarCondicionesMecanicas(List<NovedadMecanica> novedades) {
        exigirEnCurso();
        reemplazarNovedades(novedades);
    }

    /**
     * Las novedades que se vuelven a reportar conservan su id y su estado (solo cambian severidad y
     * detalle); las que no vienen se quitan y las nuevas quedan abiertas.
     */
    private void reemplazarNovedades(List<NovedadMecanica> novedades) {
        List<NovedadViaje> anteriores = new ArrayList<>(condicionesMecanicas);
        List<NovedadViaje> nuevas = new ArrayList<>();
        for (NovedadMecanica n : NovedadMecanica.validar(novedades)) {
            NovedadViaje previa = anteriores.stream().filter(a -> a.esLaMisma(n)).findFirst().orElse(null);
            if (previa != null) {
                anteriores.remove(previa);
                previa.actualizar(n);
                nuevas.add(previa);
            } else {
                nuevas.add(new NovedadViaje(n));
            }
        }
        this.condicionesMecanicas.clear();
        this.condicionesMecanicas.addAll(nuevas);
    }

    /**
     * Marca como resueltas por el mantenimiento las novedades indicadas de este viaje. El mantenimiento
     * debe ser de la misma embarcación y posterior al zarpe en que se reportó la novedad.
     */
    public void resolverNovedades(Collection<UUID> ids, Mantenimiento m) {
        if (!embarcacion.getId().equals(m.getEmbarcacion().getId())) {
            throw new BusinessException("La novedad del viaje " + codigo() + " es de otra embarcación");
        }
        if (m.getFechaIntervencion().isBefore(fechaHoraInicio)) {
            throw new BusinessException("La intervención no puede ser anterior al viaje " + codigo()
                    + " en que se reportó la novedad");
        }
        condicionesMecanicas.stream().filter(n -> ids.contains(n.getId()))
                .forEach(n -> n.resolver(m, m.getFechaIntervencion()));
    }

    public List<NovedadViaje> getCondicionesMecanicas() {
        return Collections.unmodifiableList(condicionesMecanicas);
    }

    public boolean sinNovedadesMecanicas() {
        return condicionesMecanicas.isEmpty();
    }

    public static String textoOPorDefecto(String valor, String porDefecto) {
        return (valor == null || valor.isBlank()) ? porDefecto : valor.trim();
    }

    public boolean esTripulante(Personal persona) {
        return tripulacion.contains(persona);
    }

    public long cantidadDeOperadores() {
        return tripulacion.stream().filter(p -> p.getRol() == Rol.OPERADOR_EMBARCACION).count();
    }

    public void agregarTripulante(Personal persona) {
        exigirEnCurso();   // una operación cerrada no cambia de tripulación (si no, la persona queda sin disponibilidad)
        if (persona.getRol() != Rol.OPERADOR_EMBARCACION && persona.getRol() != Rol.GUIA_TURISTICA) {
            throw new BusinessException("La tripulación solo incluye operadores de embarcación y guías");
        }
        tripulacion.add(persona);
    }

    /**
     * Quita a un tripulante validando ANTES de modificar: la operación en curso conserva 2 operadores
     * y al menos un guía. La disponibilidad de la persona la devuelve el servicio.
     */
    public void eliminarTripulante(Personal persona) {
        exigirEnCurso();
        if (!esTripulante(persona)) {
            throw new BusinessException("La persona no hace parte de la tripulación");
        }
        if (persona.getRol() == Rol.OPERADOR_EMBARCACION && cantidadDeOperadores() <= 2) {
            throw new BusinessException("La operación en curso debe conservar 2 operadores de embarcación");
        }
        long guias = tripulacion.stream().filter(t -> t.getRol() == Rol.GUIA_TURISTICA).count();
        if (persona.getRol() == Rol.GUIA_TURISTICA && guias <= 1) {
            throw new BusinessException("La operación en curso debe tener al menos un guía");
        }
        tripulacion.removeIf(t -> t.getId().equals(persona.getId()));
    }

    public boolean contieneGuia() {
        return tripulacion.stream().anyMatch(p -> p.getRol() == Rol.GUIA_TURISTICA);
    }

    /** Parada intermedia (p. ej. Centro – Calle 22). */
    public void registrarParada(Embarcaderos embarcadero, Instant llegada, Instant salida) {
        exigirEnCurso();
        if (!estaEnRecorrido(embarcadero) || embarcadero == embarcaderoOrigen || embarcadero == embarcaderoDestino) {
            throw new BusinessException(embarcadero + " no es una parada intermedia de este recorrido");
        }
        if (paradas.stream().anyMatch(p -> p.getEmbarcadero() == embarcadero)) {
            throw new BusinessException("La parada en " + embarcadero + " ya fue registrada");
        }
        if (!llegada.isAfter(fechaHoraInicio) || salida.isBefore(llegada)) {
            throw new BusinessException("Horas de parada inválidas: llegada después del inicio y salida después de la llegada");
        }
        paradas.add(new Parada(embarcadero, llegada, salida));
    }

    public void finalizar(Instant fin, BigDecimal horometroFinal) {
        finalizar(fin, horometroFinal, false);
    }

    /**
     * @param sinPasajeros confirmación de que el viaje salió solo con la tripulación (no llegaron pasajeros y
     *                     no se podía retrasar la rotación de embarcaciones). Solo vale si no hay ninguno registrado.
     */
    public void finalizar(Instant fin, BigDecimal horometroFinal, boolean sinPasajeros) {
        exigirEnCurso();
        if (!fin.isAfter(ultimoMomentoRegistrado())) {
            throw new BusinessException("La hora de llegada debe ser posterior al zarpe y a la última parada");
        }
        exigirHorometroCompleto();
        int pasajeros = totalUsuariosTransportados();
        if (pasajeros == 0 && !sinPasajeros) {
            throw new BusinessException("El viaje no tiene usuarios registrados. Regístrelos o confirme que el viaje "
                    + "salió sin pasajeros (solo con la tripulación) para poder finalizar.");
        }
        if (pasajeros > 0 && sinPasajeros) {
            throw new BusinessException("El viaje tiene " + pasajeros + " usuario(s) registrado(s): no puede finalizarse "
                    + "como viaje sin pasajeros");
        }
        paradas.add(new Parada(embarcaderoDestino, fin, null));
        this.fechaHoraFin = fin;
        this.horometroFinal = horometroFinal;
        this.estado = EstadoOperacion.FINALIZADA;
    }

    /** §7.1.7: suspensión por clima, nivel del río, autoridad, falla mecánica, etc. (R48: causa tipificada). */
    public void suspender(Instant momento, MotivoSuspension motivo) {
        exigirEnCurso();
        if (motivo == null) {
            throw new BusinessException("Indique el motivo de la suspensión");
        }
        if (!momento.isAfter(fechaHoraInicio)) {
            throw new BusinessException("La suspensión debe ser posterior al zarpe");
        }
        exigirHorometroCompleto();
        this.fechaHoraFin = momento;
        this.motivo = motivo;
        this.motivoSuspension = motivo.texto();
        this.estado = EstadoOperacion.SUSPENDIDA;
    }

    // ---- Horómetro (R37) ----

    /**
     * Lectura de cada motor al zarpar. Si el operador la envía, se usa (y actualiza el motor); si no,
     * se toma la última lectura conocida del motor.
     */
    public void registrarHorometrosIniciales(Map<UUID, BigDecimal> lecturas) {
        Map<UUID, BigDecimal> enviadas = lecturas == null ? Map.of() : lecturas;
        exigirMotoresDeLaEmbarcacion(enviadas.keySet());
        lecturasHorometro.clear();
        for (Motor motor : embarcacion.getMotores()) {
            BigDecimal previo = motor.getHorometroActual();
            BigDecimal inicial = enviadas.get(motor.getId());
            if (inicial != null) {
                motor.registrarLectura(inicial);          // no puede ser menor que la última conocida
            }
            lecturasHorometro.add(new LecturaHorometro(motor, motor.getHorometroActual(), previo));
        }
    }

    /**
     * Lectura de cada motor al terminar el viaje (R37: obligatoria para todos los motores); actualiza el
     * horómetro del motor.
     */
    public void registrarHorometrosFinales(Map<UUID, BigDecimal> lecturas) {
        exigirEnCurso();
        Map<UUID, BigDecimal> enviadas = lecturas == null ? Map.of() : lecturas;
        exigirMotoresDeLaEmbarcacion(enviadas.keySet());
        for (LecturaHorometro l : lecturasHorometro) {
            if (!enviadas.containsKey(l.getMotor().getId())) {
                throw new BusinessException("Falta la lectura del horómetro del " + l.getMotor().nombre().toLowerCase());
            }
        }
        for (LecturaHorometro l : lecturasHorometro) {
            BigDecimal fin = enviadas.get(l.getMotor().getId());
            l.registrarFinal(fin);
            l.getMotor().registrarLectura(fin);
        }
    }

    // ---- Corrección y anulación de un viaje en curso ----

    /**
     * Corrige datos del zarpe mal registrados mientras el viaje está en curso (hora, recorrido, horómetro
     * inicial). Un valor en null no se modifica.
     *
     * @return descripción de los cambios hechos (vacía si no cambió nada)
     */
    public List<String> corregirZarpe(Instant inicio, Embarcaderos origen, Embarcaderos destino,
                                      Map<UUID, BigDecimal> iniciales, Instant ahora) {
        exigirEnCurso();
        List<String> cambios = new ArrayList<>();

        Embarcaderos o = origen != null ? origen : embarcaderoOrigen;
        Embarcaderos d = destino != null ? destino : embarcaderoDestino;
        if (o != embarcaderoOrigen || d != embarcaderoDestino) {
            if (o == d) {
                throw new BusinessException("El embarcadero de origen y el de destino deben ser distintos");
            }
            if (!usuarios.isEmpty() || !desembarques.isEmpty() || paradas.size() > 1) {
                throw new BusinessException("El recorrido solo se corrige antes de registrar pasajeros, desembarques "
                        + "o paradas. Si el recorrido está mal y ya hay registros, suspenda el viaje y registre uno nuevo");
            }
            cambios.add("recorrido " + embarcaderoOrigen.getDescripcion() + " → " + embarcaderoDestino.getDescripcion()
                    + " por " + o.getDescripcion() + " → " + d.getDescripcion());
            this.embarcaderoOrigen = o;
            this.embarcaderoDestino = d;
        }

        Instant nuevoInicio = inicio != null ? inicio : fechaHoraInicio;
        if (!nuevoInicio.equals(fechaHoraInicio)) {
            if (nuevoInicio.isAfter(ahora)) {
                throw new BusinessException("La hora de zarpe corregida no puede ser posterior a la hora actual");
            }
            paradas.stream().filter(p -> p.getHoraLlegada() != null && !p.getHoraLlegada().isAfter(nuevoInicio))
                    .findFirst().ifPresent(p -> {
                        throw new BusinessException("La hora de zarpe debe ser anterior a la llegada a "
                                + p.getEmbarcadero().getDescripcion() + " (" + HORA.format(p.getHoraLlegada()) + ")");
                    });
            usuarios.stream().map(Usuario::getFechaHora).filter(f -> f != null && f.isBefore(nuevoInicio))
                    .min(Comparator.naturalOrder()).ifPresent(f -> {
                        throw new BusinessException("Hay pasajeros registrados a las " + HORA.format(f)
                                + ": la hora de zarpe no puede ser posterior");
                    });
            desembarques.stream().map(Desembarque::getFechaHora).filter(f -> f != null && f.isBefore(nuevoInicio))
                    .min(Comparator.naturalOrder()).ifPresent(f -> {
                        throw new BusinessException("Hay desembarques registrados a las " + HORA.format(f)
                                + ": la hora de zarpe no puede ser posterior");
                    });
            cambios.add("hora de zarpe " + HORA.format(fechaHoraInicio) + " por " + HORA.format(nuevoInicio));
            this.fechaHoraInicio = nuevoInicio;
        }

        // La parada de origen refleja el embarcadero y la hora de salida del zarpe
        if (!cambios.isEmpty() && !paradas.isEmpty()) {
            paradas.set(0, new Parada(embarcaderoOrigen, null, fechaHoraInicio));
        }

        Map<UUID, BigDecimal> enviadas = iniciales == null ? Map.of() : iniciales;
        exigirMotoresDeLaEmbarcacion(enviadas.keySet());
        for (LecturaHorometro l : lecturasHorometro) {
            BigDecimal nueva = enviadas.get(l.getMotor().getId());
            if (nueva == null || nueva.compareTo(l.getLecturaInicial()) == 0) {
                continue;
            }
            BigDecimal anterior = l.getLecturaInicial();
            l.corregirInicial(nueva);
            cambios.add("horómetro inicial del " + l.getMotor().nombre().toLowerCase() + " " + anterior + " por " + nueva);
        }
        return cambios;
    }

    /**
     * Deja el viaje listo para eliminarse (se registró por error): el horómetro de los motores vuelve al valor
     * anterior al zarpe y los cargues de combustible quedan libres para el siguiente viaje. Solo si no tiene
     * pasajeros ni desembarques registrados.
     */
    public void prepararAnulacion(Map<UUID, BigDecimal> pisos) {
        exigirEnCurso();
        int pasajeros = totalUsuariosTransportados();
        if (pasajeros > 0 || !usuarios.isEmpty() || !desembarques.isEmpty()) {
            throw new BusinessException("El viaje ya tiene " + pasajeros + " pasajero(s) registrado(s): no se puede "
                    + "anular. Corrija los datos del zarpe o suspenda el viaje");
        }
        lecturasHorometro.forEach(l -> l.revertirEnMotor(pisoDe(l, pisos)));
        abastecimientos.forEach(AbastecimientoCombustible::liberar);
        abastecimientos.clear();
    }

    private static BigDecimal pisoDe(LecturaHorometro l, Map<UUID, BigDecimal> pisos) {
        if (l.getHorometroPrevio() != null) {
            return l.getHorometroPrevio();
        }
        return pisos == null ? null : pisos.get(l.getMotor().getId());
    }

    /** R37: no se cierra un viaje sin el horómetro inicial y final de cada motor. */
    private void exigirHorometroCompleto() {
        if (lecturasHorometro.isEmpty() && !embarcacion.getMotores().isEmpty()) {
            throw new BusinessException("No se registró el horómetro de los motores al zarpar");
        }
        lecturasHorometro.stream().filter(l -> l.getLecturaFinal() == null).findFirst().ifPresent(l -> {
            throw new BusinessException("Falta la lectura final del horómetro del " + l.getMotor().nombre().toLowerCase());
        });
    }

    /** Horas de motor del viaje (suma de los motores); null si falta alguna lectura final. */
    public BigDecimal horasMotor() {
        if (!horometroCompleto()) {
            return null;
        }
        return lecturasHorometro.stream().map(LecturaHorometro::horas).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean horometroCompleto() {
        return !lecturasHorometro.isEmpty() && lecturasHorometro.stream().allMatch(l -> l.getLecturaFinal() != null);
    }

    /** Horas entre el zarpe y la llegada o suspensión; null si el viaje sigue en curso. */
    public BigDecimal horasNavegacion() {
        if (fechaHoraFin == null) {
            return null;
        }
        long minutos = java.time.Duration.between(fechaHoraInicio, fechaHoraFin).toMinutes();
        return BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP);
    }

    public List<LecturaHorometro> getLecturasHorometro() {
        return Collections.unmodifiableList(lecturasHorometro);
    }

    private void exigirMotoresDeLaEmbarcacion(Set<UUID> motorIds) {
        Set<UUID> propios = new HashSet<>();
        embarcacion.getMotores().forEach(m -> propios.add(m.getId()));
        for (UUID id : motorIds) {
            if (!propios.contains(id)) {
                throw new BusinessException("El motor " + id + " no pertenece a " + embarcacion.getNombre());
            }
        }
    }

    // ---- Cargue de combustible (§4.1, R16) ----

    /** Abastecimientos hechos antes de este zarpe: quedan en la bitácora del viaje. */
    public void registrarCargues(List<AbastecimientoCombustible> cargues) {
        cargues.forEach(a -> {
            a.asociarA(this);
            abastecimientos.add(a);
        });
        this.cargueCombustible = !abastecimientos.isEmpty();
    }

    public List<AbastecimientoCombustible> getAbastecimientos() {
        return Collections.unmodifiableList(abastecimientos);
    }

    /** Lo llama el constructor de Usuario: mantiene la lista sincronizada en memoria. */
    void agregarUsuario(Usuario usuario) {
        if (estado == EstadoOperacion.SUSPENDIDA) {
            exigirAbordajeAntesDeLaSuspension(usuario.getEmbarcaderoAbordaje());
        }
        if (estado == EstadoOperacion.PROGRAMADO) {
            throw new BusinessException("El viaje está programado: los pasajeros se registran cuando la embarcación zarpe");
        }
        usuarios.add(usuario);
    }

    /**
     * Viaje suspendido: la taquilla aún puede registrar (con su caracterización completa) a los pasajeros que
     * no alcanzó a registrar, pero solo en el origen y en las paradas por las que la embarcación alcanzó a
     * pasar antes de la suspensión. En un viaje finalizado la embarcación hizo todo el recorrido, así que se
     * admite cualquier embarcadero del recorrido (menos el destino), como mientras estaba en curso.
     */
    private void exigirAbordajeAntesDeLaSuspension(Embarcaderos abordaje) {
        if (!paradaRegistrada(abordaje)) {
            throw new BusinessException("La embarcación no alcanzó a pasar por " + abordaje.getDescripcion()
                    + " antes de la suspensión: no se pueden registrar pasajeros que abordaron allí");
        }
    }

    /** El viaje ya terminó (suspendido o finalizado): los pasajeros que falten se registran después. */
    public boolean terminado() {
        return estado == EstadoOperacion.SUSPENDIDA || estado == EstadoOperacion.FINALIZADA;
    }

    /**
     * Hora por defecto de un abordaje registrado después de que el viaje terminó: la salida de ese embarcadero
     * (o la llegada, o el zarpe), sin pasar de la hora de la suspensión o de la llegada al destino.
     */
    public Instant horaDeAbordajeEn(Embarcaderos abordaje) {
        Instant momento = paradas.stream().filter(p -> p.getEmbarcadero() == abordaje).findFirst()
                .map(p -> p.getHoraSalida() != null ? p.getHoraSalida()
                        : p.getHoraLlegada() != null ? p.getHoraLlegada() : fechaHoraInicio)
                .orElse(fechaHoraInicio);
        return fechaHoraFin != null && momento.isAfter(fechaHoraFin) ? fechaHoraFin : momento;
    }

    /**
     * Capacidad acumulada (R16): en cada tramo del recorrido, los usuarios a bordo no pueden superar la
     * capacidad de la embarcación (ver {@link #ocupacionPorTramo}).
     *
     * @param nuevo registro que se está agregando (ya está en la lista de usuarios: no se cuenta dos veces)
     */
    public void validarCapacidad(Usuario nuevo) {
        int capacidad = embarcacion.getCapacidadPasajeros();
        List<Embarcaderos> ruta = recorrido();
        int[] con = puestosPorTramo(null);
        int[] sin = puestosPorTramo(nuevo);
        for (int tramo = 0; tramo < con.length; tramo++) {
            if (con[tramo] > capacidad) {
                int existentes = sin[tramo];
                throw new BusinessException("Capacidad excedida al zarpar de " + ruta.get(tramo).getDescripcion()
                        + ": van " + existentes + " puestos ocupados y la capacidad de " + embarcacion.getNombre()
                        + " es " + capacidad + ". Pueden abordar como máximo " + Math.max(0, capacidad - existentes)
                        + " más (los niños en brazos no ocupan puesto). Si en esta parada bajaron pasajeros, registre "
                        + "primero el desembarque");
            }
        }
    }

    /**
     * Usuarios a bordo al zarpar de cada embarcadero del recorrido (índice = posición en {@link #recorrido()},
     * sin el destino final). A bordo = los que subieron hasta ahí menos los que bajaron en paradas
     * intermedias. Los que bajan en una parada son los desembarques registrados en ella; si no se ha
     * registrado ninguno, se toman los destinos declarados al abordar.
     *
     * @param excluir registro de usuarios que no se cuenta (para informar cuántos había antes), o null
     */
    public int[] ocupacionPorTramo(Usuario excluir) {
        List<Embarcaderos> ruta = recorrido();
        int[] aBordo = new int[ruta.size() - 1];
        int acumulado = 0;
        for (int i = 0; i < aBordo.length; i++) {
            Embarcaderos parada = ruta.get(i);
            if (i > 0) {
                acumulado -= bajanEn(parada, excluir);
            }
            for (Usuario u : usuarios) {
                if (u != excluir && u.getEmbarcaderoAbordaje() == parada) {
                    acumulado += u.getUsuariosTransportados();
                }
            }
            aBordo[i] = acumulado;
        }
        return aBordo;
    }

    /**
     * Niños en brazos a bordo al zarpar de cada embarcadero: los que subieron menos los registrados en
     * desembarques. Nunca más de la mitad de los que van a bordo (cada uno va cargado por otro pasajero).
     */
    public int[] enBrazosPorTramo(Usuario excluir) {
        List<Embarcaderos> ruta = recorrido();
        int[] personas = ocupacionPorTramo(excluir);
        int[] brazos = new int[ruta.size() - 1];
        int acumulado = 0;
        for (int i = 0; i < brazos.length; i++) {
            Embarcaderos parada = ruta.get(i);
            if (i > 0) {
                acumulado -= desembarques.stream().filter(d -> d.getEmbarcadero() == parada)
                        .mapToInt(Desembarque::getEnBrazos).sum();
            }
            for (Usuario u : usuarios) {
                if (u != excluir && u.getEmbarcaderoAbordaje() == parada) {
                    acumulado += u.getEnBrazos();
                }
            }
            acumulado = Math.max(0, Math.min(acumulado, personas[i] / 2));
            brazos[i] = acumulado;
        }
        return brazos;
    }

    /** Puestos ocupados al zarpar de cada embarcadero: a bordo menos los niños en brazos. */
    public int[] puestosPorTramo(Usuario excluir) {
        int[] personas = ocupacionPorTramo(excluir);
        int[] brazos = enBrazosPorTramo(excluir);
        int[] puestos = new int[personas.length];
        for (int i = 0; i < puestos.length; i++) {
            puestos[i] = personas[i] - brazos[i];
        }
        return puestos;
    }

    /** Pasajeros que bajan en una parada intermedia: los registrados o, si no hay registro, los declarados. */
    public int bajanEn(Embarcaderos parada, Usuario excluir) {
        if (tieneDesembarquesEn(parada)) {
            return desembarcadosEn(parada);
        }
        return usuarios.stream().filter(u -> u != excluir)
                .mapToInt(u -> u.getPorDestino().getOrDefault(parada, 0)).sum();
    }

    public boolean tieneDesembarquesEn(Embarcaderos parada) {
        return desembarques.stream().anyMatch(d -> d.getEmbarcadero() == parada);
    }

    public int desembarcadosEn(Embarcaderos parada) {
        return desembarques.stream().filter(d -> d.getEmbarcadero() == parada).mapToInt(Desembarque::getCantidad).sum();
    }

    /** La embarcación ya pasó por el embarcadero: tiene su parada (hora de ingreso) registrada. */
    public boolean paradaRegistrada(Embarcaderos e) {
        return paradas.stream().anyMatch(p -> p.getEmbarcadero() == e);
    }

    /** Se desembarca solo en paradas intermedias: en el destino final bajan todos. */
    public boolean esParadaIntermedia(Embarcaderos e) {
        return estaEnRecorrido(e) && e != embarcaderoOrigen && e != embarcaderoDestino;
    }

    /** Usuarios a bordo al llegar a una parada intermedia (antes de que bajen o suban). */
    public int aBordoAlLlegarA(Embarcaderos parada) {
        int idx = recorrido().indexOf(parada);
        return idx <= 0 ? 0 : ocupacionPorTramo(null)[idx - 1];
    }

    /**
     * Registra cuántos pasajeros bajaron en una parada intermedia. Varios registros en la misma parada se
     * suman (p. ej. si se cuentan por grupos). No pueden bajar más de los que venían a bordo, y la
     * ocupación resultante debe respetar la capacidad en todos los tramos.
     */
    public Desembarque registrarDesembarque(Embarcaderos parada, int cantidad, int conBicicleta, Instant momento,
                                            Personal quien) {
        return registrarDesembarque(parada, cantidad, conBicicleta, 0, momento, quien);
    }

    /** @param enBrazos de los que bajan, cuántos son niños cargados en brazos */
    public Desembarque registrarDesembarque(Embarcaderos parada, int cantidad, int conBicicleta, int enBrazos,
                                            Instant momento, Personal quien) {
        exigirEnCurso();
        if (!esParadaIntermedia(parada)) {
            throw new BusinessException(parada.getDescripcion() + " no es una parada intermedia de este recorrido; "
                    + "en el destino final desembarcan todos");
        }
        // Solo se desembarca cuando la embarcación ya llegó: el operador registra la parada (hora de ingreso)
        if (!paradaRegistrada(parada)) {
            throw new BusinessException("Aún no se ha registrado la llegada a " + parada.getDescripcion()
                    + ". El operador debe registrar la parada antes de desembarcar pasajeros");
        }
        if (cantidad <= 0) {
            throw new BusinessException("Indique cuántos pasajeros bajaron (mayor que 0)");
        }
        if (momento.isBefore(fechaHoraInicio)) {
            throw new BusinessException("El desembarque no puede ser anterior al zarpe");
        }
        int venian = aBordoAlLlegarA(parada);
        int yaBajaron = desembarcadosEn(parada);
        if (yaBajaron + cantidad > venian) {
            throw new BusinessException("Al llegar a " + parada.getDescripcion() + " venían " + venian
                    + " pasajeros a bordo" + (yaBajaron > 0 ? " y ya se registró el desembarque de " + yaBajaron : "")
                    + ". Pueden desembarcar como máximo " + Math.max(0, venian - yaBajaron));
        }
        if (conBicicleta < 0 || conBicicleta > cantidad) {
            throw new BusinessException("Las bicicletas que bajan no pueden ser más que los pasajeros que bajan");
        }
        int bicisVenian = bicicletasAlLlegarA(parada);
        int bicisBajaron = desembarques.stream().filter(x -> x.getEmbarcadero() == parada)
                .mapToInt(Desembarque::getConBicicleta).sum();
        if (bicisBajaron + conBicicleta > bicisVenian) {
            throw new BusinessException("Al llegar a " + parada.getDescripcion() + " venían " + bicisVenian
                    + " bicicleta(s) a bordo" + (bicisBajaron > 0 ? " y ya se registró la bajada de " + bicisBajaron : "")
                    + ". Pueden bajar como máximo " + Math.max(0, bicisVenian - bicisBajaron));
        }
        if (enBrazos < 0 || enBrazos > cantidad - enBrazos) {
            throw new BusinessException("Los niños en brazos que bajan deben ir cargados por otro de los pasajeros "
                    + "que bajan: como máximo " + (cantidad / 2));
        }
        int idx = recorrido().indexOf(parada);
        int brazosVenian = idx <= 0 ? 0 : enBrazosPorTramo(null)[idx - 1];
        int brazosBajaron = desembarques.stream().filter(x -> x.getEmbarcadero() == parada)
                .mapToInt(Desembarque::getEnBrazos).sum();
        if (brazosBajaron + enBrazos > brazosVenian) {
            throw new BusinessException("Al llegar a " + parada.getDescripcion() + " venían " + brazosVenian
                    + " niño(s) en brazos" + (brazosBajaron > 0 ? " y ya se registró la bajada de " + brazosBajaron : "")
                    + ". Pueden bajar como máximo " + Math.max(0, brazosVenian - brazosBajaron));
        }
        Desembarque d = new Desembarque(this, parada, cantidad, conBicicleta, enBrazos, momento, quien);
        desembarques.add(d);
        exigirCapacidadEnTodosLosTramos(d);
        return d;
    }

    /** Corrige un desembarque mal registrado mientras el viaje sigue en curso. */
    public void eliminarDesembarque(UUID desembarqueId) {
        exigirEnCurso();
        Desembarque d = desembarques.stream().filter(x -> x.getId().equals(desembarqueId)).findFirst()
                .orElseThrow(() -> new BusinessException("El desembarque no pertenece a esta operación"));
        desembarques.remove(d);
        try {
            exigirCapacidadEnTodosLosTramos(null);
        } catch (BusinessException e) {
            desembarques.add(d);
            throw new BusinessException("No se puede eliminar: sin ese desembarque los pasajeros a bordo superarían "
                    + "la capacidad. " + e.getMessage());
        }
    }

    /**
     * Bicicletas a bordo al zarpar de cada embarcadero del recorrido: las que subieron hasta ahí menos
     * las registradas en los desembarques de paradas intermedias. Sin registro de bajada, se asume que
     * siguen a bordo (lo conservador para el apoya bicicletas).
     *
     * @param excluir registro de usuarios que no se cuenta, o null
     */
    public int[] bicicletasPorTramo(Usuario excluir) {
        List<Embarcaderos> ruta = recorrido();
        int[] aBordo = new int[ruta.size() - 1];
        int acumulado = 0;
        for (int i = 0; i < aBordo.length; i++) {
            Embarcaderos parada = ruta.get(i);
            if (i > 0) {
                acumulado -= desembarques.stream().filter(d -> d.getEmbarcadero() == parada)
                        .mapToInt(Desembarque::getConBicicleta).sum();
            }
            for (Usuario u : usuarios) {
                if (u != excluir && u.getEmbarcaderoAbordaje() == parada) {
                    acumulado += u.getConBicicleta();
                }
            }
            aBordo[i] = acumulado;
        }
        return aBordo;
    }

    public int bicicletasAlLlegarA(Embarcaderos parada) {
        int idx = recorrido().indexOf(parada);
        return idx <= 0 ? 0 : bicicletasPorTramo(null)[idx - 1];
    }

    /** Apoya bicicletas: en ningún tramo pueden ir más bicicletas que los puestos de la embarcación. */
    public void validarBicicletas(Usuario nuevo) {
        if (nuevo.getConBicicleta() == 0) {
            return;
        }
        int puestos = embarcacion.getCapacidadBicicletas();
        List<Embarcaderos> ruta = recorrido();
        int[] con = bicicletasPorTramo(null);
        int[] sin = bicicletasPorTramo(nuevo);
        for (int t = 0; t < con.length; t++) {
            if (con[t] > puestos) {
                throw new BusinessException("Apoya bicicletas lleno al zarpar de " + ruta.get(t).getDescripcion()
                        + ": van " + sin[t] + " bicicleta(s) y hay " + puestos + " puestos. Pueden subir como máximo "
                        + Math.max(0, puestos - sin[t]) + " más. Si bajaron bicicletas en esta parada, regístrelas en el desembarque");
            }
        }
    }

    private void exigirCapacidadEnTodosLosTramos(Desembarque recien) {
        int capacidad = embarcacion.getCapacidadPasajeros();
        List<Embarcaderos> ruta = recorrido();
        int[] ocupacion = puestosPorTramo(null);
        int[] personas = ocupacionPorTramo(null);
        for (int t = 0; t < ocupacion.length; t++) {
            if (ocupacion[t] > capacidad || personas[t] < 0) {
                if (recien != null) {
                    desembarques.remove(recien);
                }
                throw new BusinessException("Al zarpar de " + ruta.get(t).getDescripcion() + " quedarían "
                        + ocupacion[t] + " puestos ocupados y la capacidad de " + embarcacion.getNombre() + " es "
                        + capacidad + ". Revise los abordajes y desembarques registrados");
            }
        }
    }

    public List<Desembarque> getDesembarques() {
        return Collections.unmodifiableList(desembarques);
    }

    /** Embarcaderos del recorrido en el orden en que se navegan (origen → destino). */
    public List<Embarcaderos> recorrido() {
        Embarcaderos[] todos = Embarcaderos.values();
        int paso = embarcaderoDestino.ordinal() > embarcaderoOrigen.ordinal() ? 1 : -1;
        List<Embarcaderos> ruta = new ArrayList<>();
        for (int i = embarcaderoOrigen.ordinal(); ; i += paso) {
            ruta.add(todos[i]);
            if (i == embarcaderoDestino.ordinal()) {
                return ruta;
            }
        }
    }

    /** Cantidad de pasajeros transportados en el viaje (§4.1): suma de los registros de usuarios. */
    public int totalUsuariosTransportados() {
        return usuarios.stream().mapToInt(Usuario::getUsuariosTransportados).sum();
    }

    public List<Parada> getParadas() {
        return Collections.unmodifiableList(paradas);
    }

    public Set<Personal> getTripulacion() {
        return Collections.unmodifiableSet(tripulacion);
    }

    public List<Usuario> getUsuarios() {
        return Collections.unmodifiableList(usuarios);
    }

    /** Salida de la última parada registrada (o el zarpe, si no hay paradas intermedias). */
    private Instant ultimoMomentoRegistrado() {
        return paradas.stream()
                .map(p -> p.getHoraSalida() != null ? p.getHoraSalida() : p.getHoraLlegada())
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(fechaHoraInicio);
    }

    private void exigirEnCurso() {
        if (estado == EstadoOperacion.PROGRAMADO) {
            throw new BusinessException("El viaje está programado y aún no ha zarpado");
        }
        if (estado != EstadoOperacion.EN_CURSO) {
            throw new BusinessException("La operación ya está " + estado);
        }
    }

    private void exigirProgramado() {
        if (estado != EstadoOperacion.PROGRAMADO) {
            throw new BusinessException("Solo se puede modificar la programación de un viaje que aún no ha zarpado");
        }
    }

    /** Se aborda en cualquier embarcadero del recorrido, menos en el destino final. */
    public boolean admiteAbordajeEn(Embarcaderos embarcadero) {
        return estaEnRecorrido(embarcadero) && embarcadero != embarcaderoDestino;
    }

    /** El destino debe estar más adelante que el abordaje, en el sentido de la operación. */
    public boolean esDestinoValido(Embarcaderos abordaje, Embarcaderos destino) {
        if (!estaEnRecorrido(destino)) {
            return false;
        }
        int sentido = Integer.signum(embarcaderoDestino.ordinal() - embarcaderoOrigen.ordinal());
        return Integer.signum(destino.ordinal() - abordaje.ordinal()) == sentido;
    }

    private boolean estaEnRecorrido(Embarcaderos e) {
        int min = Math.min(embarcaderoOrigen.ordinal(), embarcaderoDestino.ordinal());
        int max = Math.max(embarcaderoOrigen.ordinal(), embarcaderoDestino.ordinal());
        return e.ordinal() >= min && e.ordinal() <= max;
    }
}