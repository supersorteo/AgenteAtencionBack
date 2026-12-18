package com.agente.atencion.controller;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.security.AuthUtils;
import com.agente.atencion.service.ApiKeyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/integraciones/{tenantId}/claves")
public class IntegracionController {

    record CrearClaveRequest(@NotBlank @Size(max = 60) String nombre) {}

    record ClaveResponse(Long id, String nombre, String prefijo, boolean activa, LocalDateTime creadaAt,
                         LocalDateTime ultimoUsoAt, LocalDateTime revocadaAt) {
        static ClaveResponse de(ApiKey c) {
            return new ClaveResponse(c.getId(), c.getNombre(), c.getPrefijo(), c.isActiva(), c.getCreadaAt(),
                c.getUltimoUsoAt(), c.getRevocadaAt());
        }
    }

    record ClaveCreadaResponse(ClaveResponse clave, String valor) {}

    private final ApiKeyService claves;

    public IntegracionController(ApiKeyService claves) {
        this.claves = claves;
    }

    @GetMapping
    public ResponseEntity<List<ClaveResponse>> listar(@PathVariable String tenantId, Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return ResponseEntity.ok(claves.listar(tenantId).stream().map(ClaveResponse::de).toList());
    }

    @PostMapping
    public ResponseEntity<ClaveCreadaResponse> crear(@PathVariable String tenantId, @Valid @RequestBody CrearClaveRequest request,
                                                      Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        ApiKeyService.ClaveCreada creada = claves.crear(tenantId, request.nombre());
        return ResponseEntity.status(HttpStatus.CREATED)
            .header("Cache-Control", "no-store")
            .body(new ClaveCreadaResponse(ClaveResponse.de(creada.clave()), creada.valor()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revocar(@PathVariable String tenantId, @PathVariable Long id, Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        claves.revocar(tenantId, id);
        return ResponseEntity.noContent().build();
    }
}
