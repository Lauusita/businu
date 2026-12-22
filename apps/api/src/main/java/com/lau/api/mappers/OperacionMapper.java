package com.lau.api.mappers;

import com.lau.api.dominio.Operacion;
import com.lau.api.dominio.Personal;
import com.lau.api.dominio.VerificacionPrevia;
import com.lau.api.dto.comun.NovedadMecanicaDTO;
import com.lau.api.dto.operacion.OperacionResponse;
import com.lau.api.dto.operacion.OperacionResponse.EmbarcacionResumen;
import com.lau.api.dto.operacion.OperacionResponse.ParadaResponse;
import com.lau.api.dto.operacion.OperacionResponse.Tripulante;
import com.lau.api.dto.operacion.OperacionResumen;
import com.lau.api.dto.operacion.VerificacionPreviaDTO;
import com.lau.api.dominio.Usuario;
import com.lau.api.dominio.enums.operacion.Embarcaderos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OperacionMapper {

    public VerificacionPrevia toVerificacion(VerificacionPreviaDTO d) {
        return new VerificacionPrevia(d.aceiteMotor(), d.combustible(), d.sistemaDireccion(), d.bombaAchique(),
                d.lucesNavegacion(), d.chalecosSalvavidas(), d.radioComunicacion());
    }

    /** Llamar dentro de la transacción: embarcación, tripulación, paradas y usuarios son LAZY. */
    public OperacionResponse toResponse(Operacion o) {
        VerificacionPrevia v = o.getVerificacion();   // null mientras el viaje está programado
        return new OperacionResponse(
                o.getId(),
                o.codigo(),
                new EmbarcacionResumen(o.getEmbarcacion().getId(), o.getEmbarcacion().getNombre(),
                        o.getEmbarcacion().getPatente()),
                o.getEmbarcaderoOrigen().getDescripcion(),
                o.getEmbarcaderoDestino().getDescripcion(),
                o.getFechaHoraInicio(),
                o.getFechaHoraFin(),
                o.getFechaHoraProgramada(),
                o.getEstado(),
                o.getEstadoNave(),
                v == null ? null : new VerificacionPreviaDTO(v.isAceiteMotor(), v.isCombustible(), v.isSistemaDireccion(),
                        v.isBombaAchique(), v.isLucesNavegacion(), v.isChalecosSalvavidas(), v.isRadioComunicacion()),
                o.getJustificacionVerificacion(),
                o.getCondicionClimatica(),
                o.getNivelRio(),
                o.getTripulacion().stream()
                        .sorted(Comparator.comparing(Personal::getRol))
                        .map(p -> new Tripulante(p.getId(), p.nombreCompleto(), p.getRol()))
                        .toList(),
                o.getParadas().stream()
                        .map(p -> new ParadaResponse(p.getEmbarcadero().getDescripcion(), p.getHoraLlegada(), p.getHoraSalida()))
                        .toList(),
                o.sinNovedadesMecanicas(),
                NovedadMecanicaDTO.deViaje(o.getCondicionesMecanicas()),
                o.getNovedades(),
                o.getObservaciones(),
                o.getMotivoSuspension(),
                o.getHorometroFinal(),
                o.totalUsuariosTransportados(),
                o.getRegistradoPor().nombreCompleto(),
                o.isCargueCombustible(),
                o.getMotivo() == null ? null : new OperacionResponse.SuspensionDTO(o.getMotivo().getCausa(),
                        o.getMotivo().getCausa().getDescripcion(), o.getMotivo().getDetalle(), o.getMotivo().getAutoridad()),
                o.getLecturasHorometro().stream()
                        .map(l -> new OperacionResponse.HorometroDTO(l.getMotor().getId(), l.getMotor().getBanda(), l.getMotor().getSerial(),
                                l.getLecturaInicial(), l.getLecturaFinal(), l.horas()))
                        .sorted(java.util.Comparator.comparing(OperacionResponse.HorometroDTO::banda))
                        .toList(),
                o.horasMotor(),
                o.horasNavegacion(),
                o.getAbastecimientos().stream()
                        .map(a -> new OperacionResponse.CargueDTO(a.getId(), a.getFechaHora(), a.getGalones(), a.isTanqueLleno()))
                        .toList(),
                o.getEmbarcacion().getCapacidadPasajeros(),
                o.getEmbarcacion().getCapacidadBicicletas(),
                o.getDesembarques().stream()
                        .map(d -> new OperacionResponse.DesembarqueDTO(d.getId(), d.getEmbarcadero(),
                                d.getEmbarcadero().getDescripcion(), d.getCantidad(), d.getConBicicleta(), d.getEnBrazos(), d.getFechaHora(),
                                d.getRegistradoPor().nombreCompleto()))
                        .toList(),
                ocupacion(o));
    }

    private static List<OperacionResponse.OcupacionTramoDTO> ocupacion(Operacion o) {
        List<Embarcaderos> ruta = o.recorrido();
        int[] aBordo = o.ocupacionPorTramo(null);
        int[] bicis = o.bicicletasPorTramo(null);
        int[] brazos = o.enBrazosPorTramo(null);
        List<OperacionResponse.OcupacionTramoDTO> filas = new ArrayList<>();
        for (int i = 0; i < ruta.size(); i++) {
            Embarcaderos e = ruta.get(i);
            int suben = o.getUsuarios().stream().filter(u -> u.getEmbarcaderoAbordaje() == e)
                    .mapToInt(Usuario::getUsuariosTransportados).sum();
            int llegan = i == 0 ? 0 : aBordo[i - 1];
            boolean intermedia = o.esParadaIntermedia(e);
            int bajan = i == 0 ? 0 : (intermedia ? o.bajanEn(e, null) : llegan);
            int bicisSuben = o.getUsuarios().stream().filter(u -> u.getEmbarcaderoAbordaje() == e)
                    .mapToInt(Usuario::getConBicicleta).sum();
            int bicisLlegan = i == 0 ? 0 : bicis[i - 1];
            int bicisBajan = i == 0 ? 0 : (intermedia
                    ? o.getDesembarques().stream().filter(d -> d.getEmbarcadero() == e).mapToInt(d -> d.getConBicicleta()).sum()
                    : bicisLlegan);
            filas.add(new OperacionResponse.OcupacionTramoDTO(e, e.getDescripcion(), intermedia, suben, bajan,
                    intermedia && o.tieneDesembarquesEn(e), llegan, i < aBordo.length ? aBordo[i] : 0,
                    bicisSuben, bicisBajan, i < bicis.length ? bicis[i] : 0,
                    o.getUsuarios().stream().filter(u -> u.getEmbarcaderoAbordaje() == e).mapToInt(Usuario::getEnBrazos).sum(),
                    i < brazos.length ? brazos[i] : 0,
                    i < aBordo.length ? aBordo[i] - brazos[i] : 0));
        }
        return filas;
    }

    public OperacionResumen toResumen(Operacion o) {
        return new OperacionResumen(o.getId(), o.codigo(), o.getEmbarcacion().getNombre(), o.getEmbarcaderoOrigen().getDescripcion(),
                o.getEmbarcaderoDestino().getDescripcion(), o.getFechaHoraInicio(), o.getFechaHoraFin(), o.getFechaHoraProgramada(), o.getEstado(),
                o.totalUsuariosTransportados());
    }
}