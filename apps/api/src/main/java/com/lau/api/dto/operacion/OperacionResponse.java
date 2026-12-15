package com.lau.api.dto.operacion;

import com.lau.api.dominio.enums.operacion.Embarcaderos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lau.api.dominio.enums.operacion.*;
import com.lau.api.dominio.enums.personal.Rol;
import com.lau.api.dto.comun.NovedadMecanicaDTO;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OperacionResponse(
        UUID id,
        String codigo,                        // número legible: inicial embarcación + ddMM + HHmm
        EmbarcacionResumen embarcacion,
        String embarcaderoOrigen,
        String embarcaderoDestino,
        Instant fechaHoraInicio,
        Instant fechaHoraFin,
        Instant fechaHoraProgramada,          // solo si el viaje se programó con anticipación
        EstadoOperacion estado,
        EstadoNave estadoNave,
        VerificacionPreviaDTO verificacion,
        String justificacionVerificacion,
        CondicionClimatica condicionClimatica,
        NivelRio nivelRio,
        List<Tripulante> tripulacion,
        List<ParadaResponse> paradas,
        boolean sinNovedadesMecanicas,
        List<NovedadMecanicaDTO> condicionesMecanicas,
        String novedades,
        String observaciones,
        String motivoSuspension,
        BigDecimal horometroFinal,
        int totalUsuariosTransportados,
        String registradoPor,
        boolean cargueCombustible,
        SuspensionDTO suspension,             // R48: solo si el viaje fue suspendido
        List<HorometroDTO> horometros,        // R37: lectura de cada motor al zarpar y al terminar
        BigDecimal horasMotor,                // se omite si falta alguna lectura final
        BigDecimal horasNavegacion,           // se omite mientras el viaje está en curso
        List<CargueDTO> cargues,              // R16: abastecimientos anteriores al zarpe
        int capacidadPasajeros,
        int capacidadBicicletas,
        List<DesembarqueDTO> desembarques,    // pasajeros que bajaron en paradas intermedias
        List<OcupacionTramoDTO> ocupacion     // a bordo al zarpar de cada embarcadero del recorrido
) {

    public record DesembarqueDTO(UUID id, Embarcaderos embarcadero, String embarcaderoDescripcion, int cantidad,
                                 int conBicicleta, int enBrazos, Instant fechaHora, String registradoPor) { }

    /**
     * Un embarcadero del recorrido: cuántos suben, cuántos bajan (registrados o, si no hay registro, los
     * declarados al abordar) y cuántos van a bordo al zarpar. En el destino final aBordoAlZarpar es 0.
     */
    public record OcupacionTramoDTO(Embarcaderos embarcadero, String descripcion, boolean paradaIntermedia,
                                    int suben, int bajan, boolean bajanRegistrados, int aBordoAlLlegar,
                                    int aBordoAlZarpar, int bicicletasSuben, int bicicletasBajan,
                                    int bicicletasAlZarpar, int enBrazosSuben, int enBrazosAlZarpar,
                                    int puestosAlZarpar) { }

    public record SuspensionDTO(CausaSuspension causa, String causaDescripcion, String detalle, String autoridad) { }

    public record HorometroDTO(UUID motorId, BandaMotor banda, String serial, BigDecimal lecturaInicial, BigDecimal lecturaFinal,
                               BigDecimal horas) { }

    public record CargueDTO(UUID abastecimientoId, Instant fechaHora, BigDecimal galones, boolean tanqueLleno) { }

    public record EmbarcacionResumen(UUID id, Embarcaciones nombre, String patente) { }

    public record Tripulante(UUID id, String nombre, Rol rol) { }

    public record ParadaResponse(String embarcadero, Instant horaLlegada, Instant horaSalida) { }
}