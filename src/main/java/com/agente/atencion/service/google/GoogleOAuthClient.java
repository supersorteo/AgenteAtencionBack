package com.agente.atencion.service.google;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class GoogleOAuthClient {

    static final String ALCANCE = "https://www.googleapis.com/auth/calendar.events";
    private static final Logger log = LoggerFactory.getLogger(GoogleOAuthClient.class);

    private final RestClient http;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    @Autowired
    public GoogleOAuthClient(@Value("${app.google.client-id:}") String clientId,
                             @Value("${app.google.client-secret:}") String clientSecret,
                             @Value("${app.google.redirect-uri}") String redirectUri) {
        this(builderConTimeouts(), clientId, clientSecret, redirectUri);
    }

    GoogleOAuthClient(RestClient.Builder builder, String clientId, String clientSecret, String redirectUri) {
        this.http = builder.build();
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
    }

    static RestClient.Builder builderConTimeouts() {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(fabrica);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Permiso(@JsonProperty("refresh_token") String refreshToken, String scope) {}

    public boolean configurado() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    public String urlDeAutorizacion(String state) {
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
            .queryParam("client_id", "{id}")
            .queryParam("redirect_uri", "{redirect}")
            .queryParam("response_type", "code")
            .queryParam("scope", "{scope}")
            .queryParam("access_type", "offline")
            .queryParam("prompt", "consent")
            .queryParam("state", "{state}")
            .encode()
            .buildAndExpand(clientId, redirectUri, ALCANCE, state)
            .toUriString();
    }

    public Permiso canjear(String codigo) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", codigo);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");
        try {
            return http.post().uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(Permiso.class);
        } catch (RestClientException e) {
            log.warn("Google rechazó el canje del código: {}", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Google no confirmó la autorización. Probá de nuevo.");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Acceso(@JsonProperty("access_token") String accessToken) {}

    public String renovar(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", refreshToken);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("grant_type", "refresh_token");
        try {
            return http.post().uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(Acceso.class).accessToken();
        } catch (HttpClientErrorException e) {
            if (e.getResponseBodyAsString().contains("invalid_grant")) throw new PermisoRevocadoException();
            throw e;
        }
    }

    public void revocar(String token) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("token", token);
        http.post().uri("https://oauth2.googleapis.com/revoke")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
            .retrieve().toBodilessEntity();
    }
}
