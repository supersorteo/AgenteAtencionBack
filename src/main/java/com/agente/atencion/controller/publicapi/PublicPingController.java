package com.agente.atencion.controller.publicapi;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.security.ApiKeyFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/public/v1")
public class PublicPingController {

    @GetMapping("/ping")
    public Map<String, String> ping(HttpServletRequest req) {
        if (!(req.getAttribute(ApiKeyFilter.ATRIBUTO_CLAVE) instanceof ApiKey clave)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Clave de API ausente o inválida.");
        }
        return Map.of("barberia", clave.getTenantId(), "clave", clave.getNombre());
    }
}
