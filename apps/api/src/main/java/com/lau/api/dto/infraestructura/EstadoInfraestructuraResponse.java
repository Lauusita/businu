package com.lau.api.dto.infraestructura;

import com.lau.api.dominio.enums.seguimiento.ComponenteInfraestructura;
import java.util.List;

import com.lau.api.dominio.enums.seguimiento.EstadoActivo;

import java.time.Instant;

/** Tablero: estado actual de cada embarcadero y ayuda. */
public record EstadoInfraestructuraResponse(
        String tipo,                         // "EMBARCADERO" o "AYUDA"
        String identificador,                // RANCHO_GRANDE, B-03...
        EstadoActivo estadoActual,           // el peor entre sus componentes; OPERATIVO si no hay registros
        Instant ultimaRevision,
        long registrosAbiertos,
        List<EstadoComponente> componentes) { // estado vigente de cada componente con registros

    /** Último evento del componente: el estado observado en un registro o el estado al cerrarlo. */
    public record EstadoComponente(ComponenteInfraestructura componente, EstadoActivo estado, Instant desde) { }
}