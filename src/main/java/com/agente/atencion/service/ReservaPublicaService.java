package com.agente.atencion.service;

import com.agente.atencion.controller.publicapi.PublicApiDtos.BookingRequest;
import com.agente.atencion.controller.publicapi.PublicApiDtos.BookingResponse;
import com.agente.atencion.dto.TurnoCrearRequest;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.IdempotenciaApi;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.IdempotenciaApiRepository;
import com.agente.atencion.repository.TurnoRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ReservaPublicaService {

    private static final Pattern CLAVE_IDEMPOTENCIA = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    public record Resultado(BookingResponse reserva, boolean repetida) {}

    private final TurnoService turnoService;
    private final TurnoRepository turnos;
    private final BarberoRepository barberos;
    private final IdempotenciaApiRepository idempotencia;

    public ReservaPublicaService(TurnoService turnoService, TurnoRepository turnos, BarberoRepository barberos,
                                 IdempotenciaApiRepository idempotencia) {
        this.turnoService = turnoService;
        this.turnos = turnos;
        this.barberos = barberos;
        this.idempotencia = idempotencia;
    }

    // El turno y su registro de idempotencia se guardan en la misma transacción: o quedan los dos o ninguno
    @Transactional
    public Resultado reservar(ApiKey clave, String claveIdempotencia, BookingRequest pedido) {
        if (claveIdempotencia == null || !CLAVE_IDEMPOTENCIA.matcher(claveIdempotencia).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Falta la cabecera Idempotency-Key (8 a 64 caracteres: letras, números, guion y guion bajo).");
        }
        String huella = ApiKeyService.hash(canonico(pedido));

        var previo = idempotencia.findByApiKeyIdAndClave(clave.getId(), claveIdempotencia);
        if (previo.isPresent()) {
            if (!previo.get().getRequestHash().equals(huella)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Esa Idempotency-Key ya se usó con una reserva distinta.");
            }
            Turno original = turnos.findById(previo.get().getTurnoId())
                .filter(t -> t.getTenantId().equals(clave.getTenantId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "La reserva original ya no existe."));
            return new Resultado(aRespuesta(original), true);
        }

        Turno turno = turnoService.crear(clave.getTenantId(), new TurnoCrearRequest(
            pedido.barberId(), pedido.service().trim(), pedido.date(), pedido.time(),
            pedido.customerName().trim(), pedido.customerPhone(), pedido.customerEmail()));

        IdempotenciaApi registro = new IdempotenciaApi();
        registro.setApiKeyId(clave.getId());
        registro.setClave(claveIdempotencia);
        registro.setRequestHash(huella);
        registro.setTurnoId(turno.getId());
        registro.setCreadaAt(LocalDateTime.now());
        try {
            idempotencia.saveAndFlush(registro);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hay otra solicitud en curso con la misma Idempotency-Key. Reintentá.");
        }
        return new Resultado(aRespuesta(turno), false);
    }

    @Transactional(readOnly = true)
    public BookingResponse obtener(ApiKey clave, Long id) {
        return turnos.findById(id)
            .filter(t -> t.getTenantId().equals(clave.getTenantId()))
            .filter(t -> idempotencia.existsByApiKeyIdAndTurnoId(clave.getId(), t.getId()))
            .map(this::aRespuesta)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada."));
    }

    private BookingResponse aRespuesta(Turno t) {
        String barbero = barberos.findById(t.getBarberoId()).map(Barbero::getNombre).orElse(null);
        return new BookingResponse(t.getId(), estado(t.getEstado()), t.getServicio(), t.getFecha(), t.getHora(),
            t.getHoraFin(), t.getBarberoId(), barbero, t.getPaciente());
    }

    static String estado(String interno) {
        if (interno == null) return "UNKNOWN";
        return switch (interno) {
            case "RESERVADO" -> "BOOKED";
            case "COMPLETADO" -> "COMPLETED";
            case "CANCELADO" -> "CANCELLED";
            default -> interno;
        };
    }

    private static String canonico(BookingRequest p) {
        return String.join("|", String.valueOf(p.barberId()), p.service().trim(), String.valueOf(p.date()), p.time(),
            p.customerName().trim(), nz(p.customerPhone()), nz(p.customerEmail()).toLowerCase(Locale.ROOT));
    }

    private static String nz(String v) {
        return v == null ? "" : v.trim();
    }
}
