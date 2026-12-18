package com.agente.atencion.controller.publicapi;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.security.ApiKeyFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class ClienteApi {

    private ClienteApi() {}

    // Si el filtro no dejó la clave en la petición se niega: nunca se asume que está presente
    static ApiKey de(HttpServletRequest req) {
        if (req.getAttribute(ApiKeyFilter.ATRIBUTO_CLAVE) instanceof ApiKey clave) return clave;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Clave de API ausente o inválida.");
    }
}
