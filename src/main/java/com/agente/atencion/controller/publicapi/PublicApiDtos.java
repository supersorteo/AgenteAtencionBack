package com.agente.atencion.controller.publicapi;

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
        @NotNull Long barberId,
        @NotBlank @Size(max = 100) String service,
        @NotNull LocalDate date,
        @NotBlank @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "formato HH:mm") String time,
        @NotBlank @Size(max = 100) String customerName,
        @Size(max = 30) String customerPhone,
        @Email @Size(max = 120) String customerEmail
    ) {}

    public record BookingResponse(Long id, String status, String service, LocalDate date, String time, String endTime,
                                  Long barberId, String barberName, String customerName) {}
}
