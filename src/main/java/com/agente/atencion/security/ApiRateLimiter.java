package com.agente.atencion.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Contadores en memoria: válidos con un solo servidor; con varios haría falta un almacén compartido
@Component
public class ApiRateLimiter {

    public static final int LIMITE_LECTURAS = 60;
    public static final int LIMITE_ESCRITURAS = 10;
    public static final int LIMITE_FALLOS_POR_IP = 30;
    private static final int UMBRAL_LIMPIEZA = 5_000;

    public record Resultado(boolean permitido, int limite, long restante, long segundosEspera) {}

    private final Map<String, Bucket> porClave = new ConcurrentHashMap<>();
    private final Map<String, Bucket> fallosPorIp = new ConcurrentHashMap<>();

    public Resultado consumir(Long claveId, boolean escritura) {
        int limite = escritura ? LIMITE_ESCRITURAS : LIMITE_LECTURAS;
        Bucket bucket = porClave.computeIfAbsent(claveId + (escritura ? ":w" : ":r"), k -> nuevo(limite));
        ConsumptionProbe sonda = bucket.tryConsumeAndReturnRemaining(1);
        long espera = sonda.isConsumed() ? 0 : Math.max(1, (long) Math.ceil(sonda.getNanosToWaitForRefill() / 1_000_000_000.0));
        return new Resultado(sonda.isConsumed(), limite, sonda.getRemainingTokens(), espera);
    }

    // Los intentos con clave inválida también cuestan una consulta: se frenan por IP
    public boolean registrarFallo(String ip) {
        if (fallosPorIp.size() > UMBRAL_LIMPIEZA) {
            fallosPorIp.entrySet().removeIf(e -> e.getValue().getAvailableTokens() >= LIMITE_FALLOS_POR_IP);
        }
        return fallosPorIp.computeIfAbsent(ip, k -> nuevo(LIMITE_FALLOS_POR_IP)).tryConsume(1);
    }

    private static Bucket nuevo(int porMinuto) {
        return Bucket.builder()
            .addLimit(Bandwidth.builder().capacity(porMinuto).refillGreedy(porMinuto, Duration.ofMinutes(1)).build())
            .build();
    }
}
