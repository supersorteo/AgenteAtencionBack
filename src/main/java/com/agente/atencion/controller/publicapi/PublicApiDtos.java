package com.agente.atencion.controller.publicapi;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public final class PublicApiDtos {

    private PublicApiDtos() {}

    public record ServiceItem(String name, String description, Double price, Integer durationMinutes, String category) {}

    public record ServicesResponse(String currency, List<ServiceItem> services) {}

    public record BarberItem(Long id, String name, String specialty) {}

    public record BarbersResponse(List<BarberItem> barbers) {}

    public record SlotItem(String time, String endTime, Long barberId, String barberName) {}

    public record AvailabilityResponse(LocalDate date, String service, List<SlotItem> slots) {}

    public record BookingRequest(
        @Schema(description = "Id del barbero (ver /barbers).", example = "21") @NotNull Long barberId,
        @Schema(description = "Nombre exacto del servicio.", example = "Corte clásico") @NotBlank @Size(max = 100) String service,
        @Schema(description = "Fecha AAAA-MM-DD.", example = "2027-01-15") @NotNull LocalDate date,
        @Schema(description = "Hora HH:mm, uno de los horarios de /availability.", example = "10:30") @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "formato HH:mm") String time,
        @Schema(example = "Juan Pérez") @NotBlank @Size(max = 100) String customerName,
        @Schema(description = "Opcional. Con prefijo de país.", example = "+59899123456") @Size(max = 30) String customerPhone,
        @Schema(description = "Opcional. Si se envía, recibe la confirmación por correo.", example = "juan@example.com") @Email @Size(max = 120) String customerEmail
    ) {}

    public record BookingResponse(Long id,
                                  @Schema(allowableValues = {"BOOKED", "COMPLETED", "CANCELLED"}) String status, String service, LocalDate date, String time, String endTime,
                                  Long barberId, String barberName, String customerName) {}
}
