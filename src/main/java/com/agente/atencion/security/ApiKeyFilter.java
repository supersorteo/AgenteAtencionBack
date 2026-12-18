package com.agente.atencion.security;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.service.ApiKeyService;
import com.agente.atencion.service.SuscripcionService;
import com.agente.atencion.service.TenantConfigService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String PREFIJO_RUTA = "/api/public/v1/";
    public static final String ATRIBUTO_CLAVE = "corteo.apiKey";
    public static final String AUTORIDAD = "API_CLIENTE";

    private final ApiKeyService claves;
    private final TenantConfigService tenants;
    private final ApiRateLimiter limitador;

    public ApiKeyFilter(ApiKeyService claves, TenantConfigService tenants, ApiRateLimiter limitador) {
        this.claves = claves;
        this.tenants = tenants;
        this.limitador = limitador;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return !req.getRequestURI().startsWith(PREFIJO_RUTA) || "OPTIONS".equals(req.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Optional<ApiKey> clave = claves.validar(req.getHeader("X-API-Key"));
        if (clave.isEmpty()) {
            if (!limitador.registrarFallo(req.getRemoteAddr())) {
                res.setHeader("Retry-After", "60");
                problema(res, 429, "Demasiadas solicitudes", "Demasiados intentos con clave inválida. Esperá un minuto.");
                return;
            }
            res.setHeader("WWW-Authenticate", "ApiKey");
            problema(res, 401, "No autorizado", "Clave de API ausente o inválida.");
            return;
        }

        var tenant = tenants.getTenant(clave.get().getTenantId());
        if (tenant == null
                || SuscripcionService.DEMO_SLUG.equals(tenant.getId())
                || SuscripcionService.estado(tenant) != SuscripcionService.EstadoAcceso.ACTIVO) {
            problema(res, 403, "Prohibido", "La barbería de esta clave no está disponible.");
            return;
        }

        boolean escritura = !("GET".equals(req.getMethod()) || "HEAD".equals(req.getMethod()));
        ApiRateLimiter.Resultado limite = limitador.consumir(clave.get().getId(), escritura);
        res.setHeader("X-RateLimit-Limit", String.valueOf(limite.limite()));
        res.setHeader("X-RateLimit-Remaining", String.valueOf(limite.restante()));
        if (!limite.permitido()) {
            res.setHeader("Retry-After", String.valueOf(limite.segundosEspera()));
            problema(res, 429, "Demasiadas solicitudes", "Superaste el límite de " + limite.limite() + " solicitudes por minuto.");
            return;
        }

        req.setAttribute(ATRIBUTO_CLAVE, clave.get());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            clave.get(), null, List.of(new SimpleGrantedAuthority(AUTORIDAD))));
        chain.doFilter(req, res);
    }

    private static void problema(HttpServletResponse res, int estado, String titulo, String detalle) throws IOException {
        res.setStatus(estado);
        res.setContentType("application/problem+json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + titulo + "\",\"status\":" + estado
            + ",\"detail\":\"" + detalle + "\"}");
    }
}
