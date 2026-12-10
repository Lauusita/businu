package com.lau.api.dto.comunicacion;

import com.lau.api.dominio.enums.comunicacion.TipoReferenciaFalla;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Comunicación de una falla o novedad por correo al supervisor del contrato (R50, §4.4).
 * El destinatario no se elige: siempre es el correo configurado en CORREO_SUPERVISOR.
 * Para INFRAESTRUCTURA el asunto y el mensaje se generan a partir del registro si no se envían.
 */
public record ComunicacionRequest(
        @NotNull TipoReferenciaFalla referenciaTipo,
        @NotNull UUID referenciaId,
        @Size(max = 200) String asunto,
        @Size(max = 5000) String mensaje) {
}
