package com.lau.api.dto.embarcacion;

import com.lau.api.dominio.enums.operacion.BandaMotor;
import com.lau.api.dominio.enums.operacion.Embarcaciones;
import com.lau.api.dominio.enums.operacion.EstadoEmbarcacion;
import java.util.List;
import java.util.UUID;

public record EmbarcacionResponse(
        UUID id,
        Embarcaciones nombre,
        String patente,
        int capacidadPasajeros,
        int capacidadBicicletas,             // puestos del apoya bicicletas
        EstadoEmbarcacion estado,
        List<MotorDTO> motores) {

    public record MotorDTO(UUID id, BandaMotor banda, String marca, String modelo, String serial, int potenciaHp) { }
}