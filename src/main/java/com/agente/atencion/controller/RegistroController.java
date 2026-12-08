package com.agente.atencion.controller;

import com.agente.atencion.dto.RegistroRequest;
import com.agente.atencion.dto.RegistroResponse;
import com.agente.atencion.service.RegistroService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/registro")
public class RegistroController {

    private final RegistroService registroService;

    public RegistroController(RegistroService registroService) {
        this.registroService = registroService;
    }

    @PostMapping
    public ResponseEntity<RegistroResponse> registrar(@RequestBody @Valid RegistroRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(registroService.registrar(req));
    }

    @PostMapping("/renovar")
    public ResponseEntity<?> renovar(@RequestBody Map<String, String> body) {
        registroService.renovar(body.get("slug"), body.get("codigo"));
        return ResponseEntity.ok(Map.of("mensaje", "Suscripción renovada por 30 días."));
    }
}
