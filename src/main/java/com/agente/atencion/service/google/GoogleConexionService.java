package com.agente.atencion.service.google;

import com.agente.atencion.entity.GoogleConexion;
import com.agente.atencion.repository.GoogleConexionRepository;
import com.agente.atencion.service.SuscripcionService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;

@Service
public class GoogleConexionService {

    private static final Logger log = LoggerFactory.getLogger(GoogleConexionService.class);
    private static final SecureRandom RND = new SecureRandom();

    private record Pedido(String tenantId, String usuario) {}

    private final GoogleConexionRepository conexiones;
    private final GoogleOAuthClient google;
    private final TokenCifrador cifrador;
    // En memoria: alcanza con un solo servidor; si se reinicia, el admin vuelve a tocar "Conectar"
    private final Cache<String, Pedido> pedidos = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(10)).maximumSize(1000).build();

    public GoogleConexionService(GoogleConexionRepository conexiones, GoogleOAuthClient google, TokenCifrador cifrador) {
        this.conexiones = conexiones;
        this.google = google;
        this.cifrador = cifrador;
    }

    public boolean disponible() {
        return google.configurado() && cifrador.configurado();
    }

    public boolean conectado(String tenantId) {
        return conexiones.existsById(tenantId);
    }

    public String iniciar(String tenantId, String usuario) {
        // Las credenciales de la demo son públicas: cualquiera vería o cambiaría el calendario conectado
        if (SuscripcionService.DEMO_SLUG.equals(tenantId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La barbería demo no se conecta con Google.");
        }
        if (!disponible()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google Calendar no está configurado.");
        }
        byte[] azar = new byte[32];
        RND.nextBytes(azar);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(azar);
        pedidos.put(state, new Pedido(tenantId, usuario));
        return google.urlDeAutorizacion(state);
    }

    public Optional<String> negocioDelPedido(String state) {
        return Optional.ofNullable(state == null ? null : pedidos.getIfPresent(state)).map(Pedido::tenantId);
    }

    public void completar(String tenantId, String usuario, String codigo, String state) {
        // Exigir el mismo usuario impide que alguien haga autorizar a otra persona en su propio negocio
        if (!new Pedido(tenantId, usuario).equals(pedidos.getIfPresent(state))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La autorización venció o no es válida.");
        }
        pedidos.invalidate(state);
        GoogleOAuthClient.Permiso permiso = google.canjear(codigo);
        if (permiso == null || permiso.refreshToken() == null || permiso.scope() == null
                || !Arrays.asList(permiso.scope().split(" ")).contains(GoogleOAuthClient.ALCANCE)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Falta el permiso de calendario. Volvé a conectar y marcá la casilla.");
        }
        GoogleConexion conexion = new GoogleConexion();
        conexion.setTenantId(tenantId);
        conexion.setRefreshToken(cifrador.cifrar(permiso.refreshToken()));
        conexion.setConectadoAt(LocalDateTime.now());
        conexiones.save(conexion);
    }

    public void desconectar(String tenantId) {
        conexiones.findById(tenantId).ifPresent(conexion -> {
            try {
                google.revocar(cifrador.descifrar(conexion.getRefreshToken()));
            } catch (RuntimeException e) {
                log.warn("No se pudo revocar en Google el permiso de {}", tenantId);
            }
            conexiones.delete(conexion);
        });
    }
}
