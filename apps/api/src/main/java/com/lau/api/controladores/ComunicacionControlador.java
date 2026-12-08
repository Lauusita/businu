package com.lau.api.controladores;

import com.lau.api.dominio.enums.comunicacion.TipoReferenciaFalla;
import com.lau.api.dto.comunicacion.ComunicacionRequest;
import com.lau.api.dto.comunicacion.ComunicacionResponse;
import com.lau.api.dto.personal.PersonalAuth;
import com.lau.api.servicios.ComunicacionServicio;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Constancias de comunicación de fallas y novedades por correo al supervisor del contrato (§7.1.12, R50).
 * El permiso depende del tipo de referencia y lo valida el servicio: las novedades de infraestructura
 * las comunica cualquier rol; las de operación, suspensión y mantenimiento, supervisor u operador.
 */
@RestController
@RequestMapping("/comunicaciones")
public class ComunicacionControlador {

    private final ComunicacionServicio servicio;

    public ComunicacionControlador(ComunicacionServicio servicio) {
        this.servicio = servicio;
    }

    /** Registra la constancia e intenta el envío. 201 siempre; el estado (ENVIADO/FALLIDO) va en el cuerpo. */
    @PostMapping
    public ResponseEntity<ComunicacionResponse> registrar(@Valid @RequestBody ComunicacionRequest request,
                                                          @AuthenticationPrincipal PersonalAuth auth) {
        ComunicacionResponse c = servicio.registrar(request, auth.id());
        return ResponseEntity.created(URI.create("/comunicaciones/" + c.id())).body(c);
    }

    @PostMapping("/{id}/reintentar")
    public ComunicacionResponse reintentar(@PathVariable UUID id, @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.reintentar(id, auth.id());
    }

    /** A quién llegan las comunicaciones (el correo del supervisor del contrato), o 204 si no está configurado. */
    /** Asunto y cuerpo que se generarán a partir del registro, para revisarlos antes de enviar. */
    @GetMapping("/vista-previa")
    public ComunicacionServicio.Contenido vistaPrevia(@RequestParam TipoReferenciaFalla referenciaTipo,
                                                      @RequestParam UUID referenciaId,
                                                      @AuthenticationPrincipal PersonalAuth auth) {
        return servicio.vistaPrevia(referenciaTipo, referenciaId, auth.id());
    }

    @GetMapping("/destinatario")
    public ResponseEntity<Map<String, String>> destinatario() {
        String d = servicio.destinatarioConfigurado();
        return d == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(Map.of("destinatario", d));
    }

    @GetMapping
    public List<ComunicacionResponse> listar(@RequestParam TipoReferenciaFalla referenciaTipo,
                                             @RequestParam UUID referenciaId) {
        return servicio.listar(referenciaTipo, referenciaId);
    }
}
