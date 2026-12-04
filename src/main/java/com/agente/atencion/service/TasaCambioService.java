package com.agente.atencion.service;

import com.agente.atencion.entity.ConfigGlobal;
import com.agente.atencion.repository.ConfigGlobalRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private static final String API_URL = "https://open.er-api.com/v6/latest/USD";

    private final ObjectMapper mapper = new ObjectMapper();
    private final ConfigGlobalRepository repo;

    public Map<String, Object> obtenerTasasActuales() {
        Double tasaUyu = getValorONull(CLAVE_UYU);
        Double tasaArs = getValorONull(CLAVE_ARS);
        LocalDateTime actualizadoEn = repo.findById(CLAVE_UYU)
                .map(ConfigGlobal::getActualizadoEn)
                .orElse(null);
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        result.put("tasaUyu", tasaUyu);
        result.put("tasaArs", tasaArs);
        result.put("actualizadoEn", actualizadoEn != null ? actualizadoEn.toString() : null);
        return result;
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
            log.info("API tasas-cambio status={} body-preview={}", response.statusCode(), response.body().substring(0, Math.min(120, response.body().length())));
            if (response.statusCode() != 200) throw new RuntimeException("HTTP " + response.statusCode());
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

    private Double getValorONull(String clave) {
        return repo.findById(clave)
                .map(c -> {
                    try { return Double.parseDouble(c.getValor()); }
                    catch (NumberFormatException e) { return null; }
                })
                .orElse(null);
    }
}
