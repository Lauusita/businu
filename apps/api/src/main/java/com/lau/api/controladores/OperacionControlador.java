package com.lau.api.controladores;

import com.lau.api.dominio.enums.operacion.Embarcaderos;
import com.lau.api.dto.operacion.*;
import com.lau.api.dto.personal.PersonalAuth;
import com.lau.api.servicios.OperacionServicio;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Bitácora de viaje (§4.1): zarpes, paradas y cambios de estado. */
@RestController
@RequestMapping("/operaciones")
public class OperacionControlador {

    private final OperacionServicio servicio;

    public OperacionControlador(OperacionServicio servicio) {
        this.servicio = servicio;
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping
    public ResponseEntity<OperacionResponse> crear(@Valid @RequestBody CrearOperacionRequest request,
                                                   @AuthenticationPrincipal PersonalAuth auth) {
        OperacionResponse creada = servicio.crear(request, auth.id());
        return ResponseEntity.created(URI.create("/operaciones/" + creada.id())).body(creada);
    }

    /** Agenda un viaje: embarcación, recorrido y hora. El resto del zarpe se registra al llegar la hora. */
    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/programados")
    public ResponseEntity<OperacionResponse> programar(@Valid @RequestBody ProgramarViajeRequest request,
                                                       @AuthenticationPrincipal PersonalAuth auth) {
        OperacionResponse creada = servicio.programar(request, auth.id());
        return ResponseEntity.created(URI.create("/operaciones/" + creada.id())).body(creada);
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PatchMapping("/{id}/programacion")
    public OperacionResponse reprogramar(@PathVariable UUID id, @Valid @RequestBody ReprogramarViajeRequest request,
                                         @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.reprogramar(id, request, auth.id());
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @DeleteMapping("/{id}/programacion")
    public ResponseEntity<Void> cancelarProgramacion(@PathVariable UUID id, @AuthenticationPrincipal PersonalAuth auth) {
        servicio.cancelarProgramacion(id, auth.id());
        return ResponseEntity.noContent().build();
    }

    /** Llegó la hora del viaje programado: se completa el zarpe y el viaje queda en curso. */
    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/zarpe")
    public OperacionResponse iniciar(@PathVariable UUID id, @Valid @RequestBody IniciarZarpeRequest request,
                                     @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.iniciar(id, request, auth.id());
    }

    @GetMapping("/{id}")
    public OperacionResponse obtener(@PathVariable UUID id) {
        return servicio.obtener(id);
    }

    @GetMapping
    public PagedModel<OperacionResumen> listar(
            @ModelAttribute OperacionFilter filtro,
            @PageableDefault(size = 20, sort = "fechaHoraInicio", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(servicio.listar(filtro, pageable));
    }

    @GetMapping("/abiertas")
    public List<OperacionResumen> abiertas(@RequestParam(required = false) Embarcaderos embarcadero) {
        return servicio.abiertasEn(embarcadero);
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PatchMapping("/{id}")
    public OperacionResponse actualizar(@PathVariable UUID id, @Valid @RequestBody ActualizarOperacionRequest request,
                                        @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.actualizar(id, request, auth.id());
    }

    /** Corrige la hora de zarpe, el recorrido o el horómetro inicial mal registrados (viaje en curso). */
    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/correccion")
    public OperacionResponse corregirZarpe(@PathVariable UUID id, @Valid @RequestBody CorregirZarpeRequest request,
                                           @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.corregirZarpe(id, request, auth.id());
    }

    /** Anula un viaje en curso registrado por error (sin pasajeros): deshace el zarpe por completo. */
    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/anulacion")
    public ResponseEntity<Void> anular(@PathVariable UUID id, @Valid @RequestBody AnularOperacionRequest request,
                                       @AuthenticationPrincipal PersonalAuth auth) {
        servicio.anular(id, request, auth.id());
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/tripulacion/{personalId}")
    public OperacionResponse agregarTripulante(@PathVariable UUID id, @PathVariable UUID personalId,
                                               @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.agregarTripulante(id, personalId, auth.id());
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/paradas")
    public OperacionResponse registrarParada(@PathVariable UUID id, @Valid @RequestBody ParadaRequest request,
                                             @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.registrarParada(id, request, auth.id());
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/finalizar")
    public OperacionResponse finalizar(@PathVariable UUID id, @Valid @RequestBody FinalizarOperacionRequest request,
                                       @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.finalizar(id, request, auth.id());
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @PostMapping("/{id}/suspender")
    public OperacionResponse suspender(@PathVariable UUID id, @Valid @RequestBody SuspenderOperacionRequest request,
                                       @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.suspender(id, request, auth.id());
    }

    @PreAuthorize("hasAnyRole('SUPERVISOR','OPERADOR_EMBARCACION')")
    @DeleteMapping("/{id}/tripulacion/{personalId}")
    public OperacionResponse eliminarTripulante(@PathVariable UUID id, @PathVariable UUID personalId,
                                                @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.eliminarTripulante(id, personalId, auth.id());
    }

    /** Pasajeros que bajan en una parada intermedia (libera cupo para los que suben ahí). */
    @PostMapping("/{id}/desembarques")
    public OperacionResponse registrarDesembarque(@PathVariable UUID id, @Valid @RequestBody DesembarqueRequest request,
                                                  @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.registrarDesembarque(id, request, auth.id());
    }

    /** Corrige un desembarque mal registrado mientras el viaje está en curso. */
    @DeleteMapping("/{id}/desembarques/{desembarqueId}")
    public OperacionResponse eliminarDesembarque(@PathVariable UUID id, @PathVariable UUID desembarqueId,
                                                 @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.eliminarDesembarque(id, desembarqueId, auth.id());
    }
}
