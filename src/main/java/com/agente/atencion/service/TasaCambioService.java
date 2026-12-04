package com.agente.atencion.service;

import com.agente.atencion.entity.ConfigGlobal;
import com.agente.atencion.repository.ConfigGlobalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TasaCambioService {

    private static final String CLAVE_UYU = "tasa_uyu_usd";
    private static final String CLAVE_ARS = "tasa_ars_usd";
    private static final double FALLBACK_UYU = 40.0;
    private static final double FALLBACK_ARS = 1500.0;
    private static final String API_URL = "https://api.frankfurter.app/latest?from=USD&to=UYU,ARS";

    private final ObjectMapper mapper = new ObjectMapper();
    private final ConfigGlobalRepository repo;

    @PostConstruct
    public void inicializar() {
        try {
            actualizarDesdeApi();
        } catch (Exception e) {
            log.warn("No se pudo actualizar tasas de cambio al iniciar: {}", e.getMessage());
        }
    }

    public Map<String, Object> obtenerTasasActuales() {
        double tasaUyu = getValor(CLAVE_UYU, FALLBACK_UYU);
        double tasaArs = getValor(CLAVE_ARS, FALLBACK_ARS);
        LocalDateTime actualizadoEn = repo.findById(CLAVE_UYU)
                .map(ConfigGlobal::getActualizadoEn)
                .orElse(null);
        return Map.of("tasaUyu", tasaUyu, "tasaArs", tasaArs, "actualizadoEn",
                actualizadoEn != null ? actualizadoEn.toString() : "");
    }

    @Transactional
    public Map<String, Object> actualizarDesdeApi() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode root = mapper.readTree(response.body());
            JsonNode rates = root.get("rates");
            double uyu = rates.get("UYU").asDouble();
            double ars = rates.get("ARS").asDouble();
            guardarManual(uyu, ars);
            log.info("Tasas actualizadas desde API: UYU={} ARS={}", uyu, ars);
            return obtenerTasasActuales();
        } catch (Exception e) {
            log.error("Error al obtener tasas de cambio desde API: {}", e.getMessage());
            throw new RuntimeException("No se pudo obtener la tasa desde la API externa: " + e.getMessage());
        }
    }

    @Transactional
    public void guardarManual(double tasaUyu, double tasaArs) {
        LocalDateTime ahora = LocalDateTime.now();
        guardarClave(CLAVE_UYU, String.valueOf(tasaUyu), ahora);
        guardarClave(CLAVE_ARS, String.valueOf(tasaArs), ahora);
    }

    private void guardarClave(String clave, String valor, LocalDateTime ahora) {
        ConfigGlobal config = repo.findById(clave).orElseGet(() -> {
            ConfigGlobal c = new ConfigGlobal();
            c.setClave(clave);
            return c;
        });
        config.setValor(valor);
        config.setActualizadoEn(ahora);
        repo.save(config);
    }

    private double getValor(String clave, double fallback) {
        return repo.findById(clave)
                .map(c -> {
                    try { return Double.parseDouble(c.getValor()); }
                    catch (NumberFormatException e) { return fallback; }
                })
                .orElse(fallback);
    }
}
