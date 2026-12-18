package com.agente.atencion.controller.publicapi;

import com.agente.atencion.entity.ApiKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/public/v1")
@Tag(name = "Conexión", description = "Verificación de la clave.")
public class PublicPingController {

    @Operation(summary = "Verifica la clave", description = "Devuelve la barbería y el nombre de la clave. Sirve para probar la integración.")
    @GetMapping("/ping")
    public Map<String, String> ping(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        return Map.of("barberia", clave.getTenantId(), "clave", clave.getNombre());
    }
}
