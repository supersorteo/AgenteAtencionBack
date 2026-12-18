package com.agente.atencion.controller.publicapi;

import com.agente.atencion.controller.publicapi.PublicApiDtos.BookingResponse;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Servicio;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.security.ApiKeyFilter;
import com.agente.atencion.service.DisponibilidadService;
import com.agente.atencion.service.ReservaPublicaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicApiControllerTest {

    private static final String CUERPO = "{\"barberId\":3,\"service\":\"Corte\",\"date\":\"2027-01-15\",\"time\":\"10:30\","
        + "\"customerName\":\"Juan\",\"customerPhone\":\"099123456\",\"customerEmail\":\"juan@correo.com\"}";

    private ServicioRepository servicios;
    private BarberoRepository barberos;
    private NegocioConfigRepository configuraciones;
    private DisponibilidadService disponibilidad;
    private ReservaPublicaService reservas;
    private MockMvc mvc;
    private ApiKey clave;

    @BeforeEach
    void preparar() {
        servicios = mock(ServicioRepository.class);
        barberos = mock(BarberoRepository.class);
        configuraciones = mock(NegocioConfigRepository.class);
        disponibilidad = mock(DisponibilidadService.class);
        reservas = mock(ReservaPublicaService.class);
        clave = new ApiKey();
        clave.setId(5L);
        clave.setTenantId("sur");
        clave.setNombre("Sitio");
        var validador = new LocalValidatorFactoryBean();
        validador.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new PublicApiController(servicios, barberos, configuraciones, disponibilidad, reservas))
            .setControllerAdvice(new PublicApiExceptionHandler())
            .setValidator(validador)
            .build();
    }

    @Test
    void serviciosSoloDeLaBarberiaDeLaClaveConMoneda() throws Exception {
        NegocioConfig cfg = new NegocioConfig();
        cfg.setMoneda("UYU");
        when(configuraciones.findById("sur")).thenReturn(Optional.of(cfg));
        Servicio s = new Servicio();
        s.setNombre("Corte");
        s.setPrecio(450.0);
        s.setDuracionMinutos(30);
        when(servicios.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(s));

        mvc.perform(get("/api/public/v1/services").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currency").value("UYU"))
            .andExpect(jsonPath("$.services[0].name").value("Corte"))
            .andExpect(jsonPath("$.services[0].price").value(450.0))
            .andExpect(jsonPath("$.services[0].durationMinutes").value(30));
    }

    @Test
    void barberosNoExponenEmail() throws Exception {
        Barbero b = new Barbero();
        b.setId(3L);
        b.setNombre("Pedro");
        b.setEspecialidad("Barba");
        b.setEmail("pedro@privado.com");
        when(barberos.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(b));

        mvc.perform(get("/api/public/v1/barbers").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.barbers[0].name").value("Pedro"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("privado.com"))));
    }

    @Test
    void disponibilidadUsaLaBarberiaDeLaClave() throws Exception {
        LocalDate fecha = LocalDate.now().plusDays(3);
        when(disponibilidad.calcular("sur", fecha, "Corte", null))
            .thenReturn(List.of(new DisponibilidadService.SlotDisponible("10:00", "10:30", 3L, "Pedro")));

        mvc.perform(get("/api/public/v1/availability").param("date", fecha.toString()).param("service", "Corte")
                .requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.slots[0].time").value("10:00"))
            .andExpect(jsonPath("$.slots[0].barberName").value("Pedro"));
    }

    @Test
    void disponibilidadConFechaInvalidaOLejanaDa400EnFormatoProblem() throws Exception {
        mvc.perform(get("/api/public/v1/availability").param("date", "15-01-2027").param("service", "Corte")
                .requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        mvc.perform(get("/api/public/v1/availability").param("date", LocalDate.now().plusDays(400).toString())
                .param("service", "Corte").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("180")));
        mvc.perform(get("/api/public/v1/availability").param("date", LocalDate.now().toString())
                .requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(disponibilidad);
    }

    @Test
    void reservaNuevaDa201YRepetidaDa200ConCabecera() throws Exception {
        var respuesta = new BookingResponse(70L, "BOOKED", "Corte", LocalDate.of(2027, 1, 15), "10:30", "11:00", 3L, "Pedro", "Juan");
        when(reservas.reservar(eq(clave), eq("reserva-0001"), any())).thenReturn(new ReservaPublicaService.Resultado(respuesta, false));
        when(reservas.reservar(eq(clave), eq("reserva-0002"), any())).thenReturn(new ReservaPublicaService.Resultado(respuesta, true));

        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(CUERPO)
                .header("Idempotency-Key", "reserva-0001").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(70))
            .andExpect(jsonPath("$.status").value("BOOKED"))
            .andExpect(header().doesNotExist("Idempotent-Replayed"));
        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(CUERPO)
                .header("Idempotency-Key", "reserva-0002").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isOk())
            .andExpect(header().string("Idempotent-Replayed", "true"));
    }

    @Test
    void reservaConCamposInvalidosDa400ConLaListaDeErrores() throws Exception {
        String malo = "{\"barberId\":null,\"service\":\"\",\"date\":\"2027-01-15\",\"time\":\"25:99\",\"customerName\":\"Juan\",\"customerEmail\":\"no-es-email\"}";

        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(malo)
                .header("Idempotency-Key", "reserva-0001").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
            .andExpect(jsonPath("$.errors.length()").value(4));
        verifyNoInteractions(reservas);
    }

    @Test
    void cuerpoQueNoEsJsonDa400() throws Exception {
        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content("{no es json")
                .header("Idempotency-Key", "reserva-0001").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @Test
    void erroresDeNegocioSeTraducenAProblemSinDetallesInternos() throws Exception {
        when(reservas.reservar(any(), any(), any()))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "El horario ya no está disponible."));
        when(reservas.obtener("sur", 99L)).thenThrow(new RuntimeException("select * from turnos ... secreto"));

        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(CUERPO)
                .header("Idempotency-Key", "reserva-0001").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("El horario ya no está disponible."));
        mvc.perform(get("/api/public/v1/bookings/99").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isInternalServerError())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secreto"))));
    }

    @Test
    void consultarReservaUsaLaBarberiaDeLaClave() throws Exception {
        var respuesta = new BookingResponse(70L, "BOOKED", "Corte", LocalDate.of(2027, 1, 15), "10:30", "11:00", 3L, "Pedro", "Juan");
        when(reservas.obtener("sur", 70L)).thenReturn(respuesta);

        mvc.perform(get("/api/public/v1/bookings/70").requestAttr(ApiKeyFilter.ATRIBUTO_CLAVE, clave))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.barberName").value("Pedro"));
    }

    @Test
    void sinLaClaveDelFiltroTodoDa401() throws Exception {
        mvc.perform(get("/api/public/v1/services")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/public/v1/barbers")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/public/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(CUERPO)
                .header("Idempotency-Key", "reserva-0001")).andExpect(status().isUnauthorized());
        verifyNoInteractions(reservas);
    }
}
