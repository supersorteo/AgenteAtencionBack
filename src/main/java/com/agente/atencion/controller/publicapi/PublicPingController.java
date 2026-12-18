package com.agente.atencion.controller.publicapi;

import com.agente.atencion.entity.ApiKey;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/public/v1")
public class PublicPingController {

    @GetMapping("/ping")
    public Map<String, String> ping(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        return Map.of("barberia", clave.getTenantId(), "clave", clave.getNombre());
    }
}
