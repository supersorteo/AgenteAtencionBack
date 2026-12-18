package com.agente.atencion.controller.publicapi;

import com.agente.atencion.controller.publicapi.PublicApiDtos.*;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.service.DisponibilidadService;
import com.agente.atencion.service.ReservaPublicaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Turnos", description = "Catálogo, disponibilidad y reservas de la barbería dueña de la clave.")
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

    @Operation(summary = "Lista los servicios activos", description = "Incluye precio, duración y la moneda configurada por la barbería (puede ser nula).")
    @GetMapping("/services")
    public ServicesResponse servicios(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        String moneda = configuraciones.findById(clave.getTenantId()).map(NegocioConfig::getMoneda).orElse(null);
        List<ServiceItem> items = servicios.findByTenantIdAndActivoTrue(clave.getTenantId()).stream()
            .map(s -> new ServiceItem(s.getNombre(), s.getDescripcion(), s.getPrecio(), s.getDuracionMinutos(), s.getCategoria()))
            .toList();
        return new ServicesResponse(moneda, items);
    }

    @Operation(summary = "Lista los barberos activos")
    @GetMapping("/barbers")
    public BarbersResponse barberos(HttpServletRequest req) {
        ApiKey clave = ClienteApi.de(req);
        return new BarbersResponse(barberos.findByTenantIdAndActivoTrue(clave.getTenantId()).stream()
            .map(b -> new BarberItem(b.getId(), b.getNombre(), b.getEspecialidad()))
            .toList());
    }

    @Operation(summary = "Horarios libres para un servicio en una fecha",
        description = "Hasta 180 días a futuro. Sin `barberId` devuelve los horarios de todos los barberos.")
    @ApiResponse(responseCode = "200", description = "Horarios libres (lista vacía si no hay).")
    @ApiResponse(responseCode = "400", description = "Fecha o servicio inválidos, o fecha más allá de 180 días.")
    @GetMapping("/availability")
    public AvailabilityResponse disponibilidad(HttpServletRequest req,
            @Parameter(description = "Fecha en formato AAAA-MM-DD.", example = "2027-01-15")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "Nombre exacto del servicio, tal como lo devuelve /services.", example = "Corte clásico")
            @RequestParam String service,
            @Parameter(description = "Limita la búsqueda a un barbero.", example = "21")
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

    @Operation(summary = "Crea una reserva",
        description = "Dispara los mismos efectos que una reserva hecha desde la web: correo al cliente, aviso al barbero y evento en Google Calendar si está conectado.")
    @ApiResponse(responseCode = "201", description = "Reserva creada.")
    @ApiResponse(responseCode = "200", description = "Repetición de una solicitud ya procesada (cabecera `Idempotent-Replayed: true`).")
    @ApiResponse(responseCode = "400", description = "Datos inválidos: barbero o servicio inexistente, fecha pasada, horario no válido, o `Idempotency-Key` ausente o mal formada.")
    @ApiResponse(responseCode = "409", description = "El horario ya no está disponible, o hay otra solicitud en curso con la misma `Idempotency-Key`.")
    @ApiResponse(responseCode = "422", description = "La `Idempotency-Key` ya se usó con un cuerpo distinto.")
    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> reservar(HttpServletRequest req,
            @Parameter(description = "Identificador único de esta intención de reserva (8 a 64 caracteres: letras, números, _ y -).",
                example = "reserva-2027-01-15-0001", required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String claveIdempotencia,
            @Valid @RequestBody BookingRequest pedido) {
        ReservaPublicaService.Resultado r = reservas.reservar(ClienteApi.de(req), claveIdempotencia, pedido);
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.status(r.repetida() ? HttpStatus.OK : HttpStatus.CREATED);
        if (r.repetida()) respuesta.header("Idempotent-Replayed", "true");
        return respuesta.body(r.reserva());
    }

    @Operation(summary = "Consulta una reserva creada con esta clave",
        description = "Devuelve 404 si la reserva no existe o la creó otra clave u otro canal.")
    @ApiResponse(responseCode = "200", description = "Reserva encontrada.")
    @ApiResponse(responseCode = "404", description = "Reserva no encontrada.")
    @GetMapping("/bookings/{id}")
    public BookingResponse reserva(HttpServletRequest req, @PathVariable Long id) {
        return reservas.obtener(ClienteApi.de(req), id);
    }
}
