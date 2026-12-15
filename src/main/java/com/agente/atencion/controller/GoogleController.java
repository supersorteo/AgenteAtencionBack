package com.agente.atencion.controller;

import com.agente.atencion.security.AuthUtils;
import com.agente.atencion.security.UsuarioAutenticado;
import com.agente.atencion.service.google.GoogleConexionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;

@RestController
public class GoogleController {

    record EstadoResponse(boolean disponible, boolean conectado) {}
    record AutorizacionResponse(String url) {}
    record ConectarRequest(@NotBlank @Size(max = 2048) String codigo, @NotBlank @Size(max = 128) String state) {}

    private final GoogleConexionService conexiones;
    private final String frontend;

    public GoogleController(GoogleConexionService conexiones,
                            @Value("${APP_PUBLIC_URL:http://localhost:4200}") String frontend) {
        this.conexiones = conexiones;
        this.frontend = frontend;
    }

    @GetMapping("/api/v1/google/{tenantId}")
    public ResponseEntity<EstadoResponse> estado(@PathVariable String tenantId, Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return ResponseEntity.ok(new EstadoResponse(conexiones.disponible(), conexiones.conectado(tenantId)));
    }

    @PostMapping("/api/v1/google/{tenantId}/autorizacion")
    public ResponseEntity<AutorizacionResponse> autorizacion(@PathVariable String tenantId, Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return ResponseEntity.ok(new AutorizacionResponse(conexiones.iniciar(tenantId, usuario(auth))));
    }

    @PostMapping("/api/v1/google/{tenantId}/conexion")
    public ResponseEntity<Void> conectar(@PathVariable String tenantId, @Valid @RequestBody ConectarRequest request,
                                         Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        conexiones.completar(tenantId, usuario(auth), request.codigo(), request.state());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/v1/google/{tenantId}/conexion")
    public ResponseEntity<Void> desconectar(@PathVariable String tenantId, Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        conexiones.desconectar(tenantId);
        return ResponseEntity.noContent().build();
    }

    // Google vuelve acá sin sesión: solo reenvía al panel, que termina la conexión ya autenticado
    @GetMapping("/api/google/callback")
    public ResponseEntity<Void> retorno(@RequestParam(required = false) String code,
                                        @RequestParam(required = false) String state,
                                        @RequestParam(required = false) String error) {
        var destino = UriComponentsBuilder.fromUriString(frontend);
        var negocio = conexiones.negocioDelPedido(state);
        if (negocio.isEmpty()) {
            destino.path("/").queryParam("google", "error");
        } else {
            destino.pathSegment(negocio.get(), "admin");
            if (error != null || code == null) destino.queryParam("google", "cancelado");
            else destino.queryParam("google_code", "{code}").queryParam("google_state", "{state}");
        }
        URI url = destino.encode().buildAndExpand(
            Map.of("code", String.valueOf(code), "state", String.valueOf(state))).toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(url).build();
    }

    private static String usuario(Authentication auth) {
        return ((UsuarioAutenticado) auth.getPrincipal()).username();
    }
}
