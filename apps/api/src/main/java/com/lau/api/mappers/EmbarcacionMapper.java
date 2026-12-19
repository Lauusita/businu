package com.lau.api.mappers;

import com.lau.api.dominio.Embarcacion;
import com.lau.api.dominio.enums.operacion.EstadoEmbarcacion;
import com.lau.api.dto.embarcacion.EmbarcacionResponse;
import com.lau.api.repositorio.SuspensionEmbarcacionRepositorio;
import org.springframework.stereotype.Component;

@Component
public class EmbarcacionMapper {

    private final SuspensionEmbarcacionRepositorio suspensiones;

    public EmbarcacionMapper(SuspensionEmbarcacionRepositorio suspensiones) {
        this.suspensiones = suspensiones;
    }

    /** Llamar dentro de la transacción: los motores son LAZY. */
    public EmbarcacionResponse toResponse(Embarcacion e) {
        return new EmbarcacionResponse(e.getId(), e.getNombre(), e.getPatente(), e.getCapacidadPasajeros(),
                e.getCapacidadBicicletas(),
                estado(e),
                e.getMotores().stream()
                        .map(m -> new EmbarcacionResponse.MotorDTO(m.getId(), m.getBanda(), m.getMarca(), m.getModelo(),
                                m.getSerial(), m.getPotenciaHp()))
                        .sorted(java.util.Comparator.comparing(EmbarcacionResponse.MotorDTO::banda))
                        .toList());
    }

    /**
     * Estado derivado, no almacenado: la única restricción real para zarpar es una suspensión vigente (R48),
     * así que la embarcación está FUERA_DE_SERVICIO mientras la tenga y OPERATIVA en otro caso.
     */
    public EstadoEmbarcacion estado(Embarcacion e) {
        return suspensiones.existsByEmbarcacionIdAndFechaFinIsNull(e.getId())
                ? EstadoEmbarcacion.FUERA_DE_SERVICIO
                : EstadoEmbarcacion.OPERATIVA;
    }
}
