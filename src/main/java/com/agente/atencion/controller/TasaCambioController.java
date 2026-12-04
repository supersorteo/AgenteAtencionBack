package com.agente.atencion.controller;

import com.agente.atencion.service.TasaCambioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class TasaCambioController {

    private final TasaCambioService service;

    @GetMapping("/api/v1/tasas-cambio")
    public ResponseEntity<Map<String, Object>> obtener() {
        return ResponseEntity.ok(service.obtenerTasasActuales());
    }

    @PostMapping("/api/v1/superadmin/tasas-cambio/actualizar")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Map<String, Object>> actualizarDesdeApi() {
        try {
            return ResponseEntity.ok(service.actualizarDesdeApi());
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/api/v1/superadmin/tasas-cambio")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> guardarManual(@RequestBody Map<String, Double> body) {
        double tasaUyu = body.getOrDefault("tasaUyu", 40.0);
        double tasaArs = body.getOrDefault("tasaArs", 1500.0);
        service.guardarManual(tasaUyu, tasaArs);
        return ResponseEntity.ok().build();
    }
}
