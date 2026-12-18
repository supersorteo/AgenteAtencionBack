package com.agente.atencion.controller.publicapi;

import com.agente.atencion.controller.publicapi.PublicApiDtos.*;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.service.DisponibilidadService;
import com.agente.atencion.service.ReservaPublicaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/public/v1")
public class PublicApiController {

    private static final int DIAS_MAXIMOS_DISPONIBILIDAD = 180;

    private final ServicioRepository servicios;
    private final BarberoRepository barberos;
    private final NegocioConfigRepository configuraciones;
    private final DisponibilidadService disponibilidad;
    private final ReservaPublicaService reservas;

    public PublicApiController(ServicioRepository servicios, BarberoRepository barberos,
                               NegocioConfigRepository configuraciones, DisponibilidadService disponibilidad,
                               ReservaPublicaService reservas) {
        this.servicios = servicios;
        this.barberos = barberos;
        this.configuraciones = configuraciones;
        this.disponibilidad = disponibilidad;
        this.reservas = reservas;
    }

    @GetMapping("/services")
    public ServicesResponse servicios(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        String moneda = configuraciones.findById(clave.getTenantId()).map(NegocioConfig::getMoneda).orElse(null);
        List<ServiceItem> items = servicios.findByTenantIdAndActivoTrue(clave.getTenantId()).stream()
            .map(s -> new ServiceItem(s.getNombre(), s.getDescripcion(), s.getPrecio(), s.getDuracionMinutos(), s.getCategoria()))
            .toList();
        return new ServicesResponse(moneda, items);
    }

    @GetMapping("/barbers")
    public BarbersResponse barberos(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        return new BarbersResponse(barberos.findByTenantIdAndActivoTrue(clave.getTenantId()).stream()
            .map(b -> new BarberItem(b.getId(), b.getNombre(), b.getEspecialidad()))
            .toList());
    }

    @GetMapping("/availability")
    public AvailabilityResponse disponibilidad(HttpServletRequest req,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String service,
            @RequestParam(required = false) Long barberId) {
        ApiKey clave = ClienteApi.de(req);
        if (service.isBlank() || service.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El servicio es obligatorio (máximo 100 caracteres).");
        }
        if (date.isAfter(LocalDate.now().plusDays(DIAS_MAXIMOS_DISPONIBILIDAD))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La fecha no puede superar los " + DIAS_MAXIMOS_DISPONIBILIDAD + " días a futuro.");
        }
        List<SlotItem> slots = disponibilidad.calcular(clave.getTenantId(), date, service.trim(), barberId).stream()
            .map(s -> new SlotItem(s.hora(), s.horaFin(), s.barberoId(), s.barberoNombre()))
            .toList();
        return new AvailabilityResponse(date, service.trim(), slots);
    }

    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> reservar(HttpServletRequest req,
            @RequestHeader(value = "Idempotency-Key", required = false) String claveIdempotencia,
            @Valid @RequestBody BookingRequest pedido) {
        ReservaPublicaService.Resultado r = reservas.reservar(ClienteApi.de(req), claveIdempotencia, pedido);
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.status(r.repetida() ? HttpStatus.OK : HttpStatus.CREATED);
        if (r.repetida()) respuesta.header("Idempotent-Replayed", "true");
        return respuesta.body(r.reserva());
    }

    @GetMapping("/bookings/{id}")
    public BookingResponse reserva(HttpServletRequest req, @PathVariable Long id) {
        return reservas.obtener(ClienteApi.de(req).getTenantId(), id);
    }
}
