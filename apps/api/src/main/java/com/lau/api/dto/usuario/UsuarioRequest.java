package com.lau.api.dto.usuario;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import com.lau.api.dominio.enums.pasajeros.GrupoEtario;
import com.lau.api.dominio.enums.pasajeros.MotivoViaje;
import com.lau.api.dominio.enums.pasajeros.Sexo;
import com.lau.api.dominio.enums.pasajeros.TipoDiscapacidad;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Lo que diligencia el taquillero por cada operación. Quién registra se toma del usuario autenticado. */
public record UsuarioRequest(
        Instant fechaHora,
        @NotNull UUID operacionId,
        @NotNull Embarcaderos embarcaderoAbordaje,
        @NotNull @Positive Integer usuariosTransportados,
        @NotEmpty Map<Sexo, @NotNull @PositiveOrZero Integer> porSexo,
        @NotEmpty Map<GrupoEtario, @NotNull @PositiveOrZero Integer> porGrupoEtario,
        @NotEmpty Map<Embarcaderos, @NotNull @PositiveOrZero Integer> porDestino,
        @NotEmpty(message = "Indique el motivo de viaje de los usuarios")
        Map<MotivoViaje, @NotNull @PositiveOrZero Integer> porMotivoViaje,   // estudio, trabajo, turismo o movilidad
        @PositiveOrZero Integer conBicicleta,                                     // opcional: 0 si falta
        @PositiveOrZero Integer enBrazos,                                         // opcional: niños hasta 2 años cargados (no ocupan puesto)
        Map<TipoDiscapacidad, @NotNull @PositiveOrZero Integer> porDiscapacidad) { // opcional: subconjunto del total
}