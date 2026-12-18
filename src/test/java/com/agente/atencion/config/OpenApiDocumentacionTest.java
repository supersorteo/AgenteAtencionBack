package com.agente.atencion.config;

import com.agente.atencion.controller.publicapi.PublicApiController;
import com.agente.atencion.controller.publicapi.PublicPingController;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.BloqueoHorarioRepository;
import com.agente.atencion.repository.HorarioBarberoRepository;
import com.agente.atencion.repository.TurnoRepository;
import com.agente.atencion.service.TenantClockService;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.service.DisponibilidadService;
import com.agente.atencion.service.ReservaPublicaService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiDocumentacionTest {

    @Configuration
    @Import({OpenApiConfig.class, PublicApiController.class, PublicPingController.class, ControladorInterno.class})
    static class Config {
        @Bean HorarioBarberoRepository horarios() { return Mockito.mock(HorarioBarberoRepository.class); }
        @Bean BloqueoHorarioRepository bloqueos() { return Mockito.mock(BloqueoHorarioRepository.class); }
        @Bean TurnoRepository turnos() { return Mockito.mock(TurnoRepository.class); }
        @Bean TenantClockService reloj() { return Mockito.mock(TenantClockService.class); }
        @Bean ServicioRepository servicios() { return Mockito.mock(ServicioRepository.class); }
        @Bean BarberoRepository barberos() { return Mockito.mock(BarberoRepository.class); }
        @Bean NegocioConfigRepository configuraciones() { return Mockito.mock(NegocioConfigRepository.class); }
        @Bean DisponibilidadService disponibilidad() { return Mockito.mock(DisponibilidadService.class); }
        @Bean ReservaPublicaService reservas() { return Mockito.mock(ReservaPublicaService.class); }
    }

    @org.springframework.web.bind.annotation.RestController
    @org.springframework.web.bind.annotation.RequestMapping("/api/v1/interno")
    static class ControladorInterno {
        @org.springframework.web.bind.annotation.GetMapping("/secreto")
        String secreto() { return "x"; }
    }

    private String generar() {
        String[] json = new String[1];
        new WebApplicationContextRunner()
            .withPropertyValues("springdoc.api-docs.path=/api/public/openapi.json", "springdoc.paths-to-match=/api/public/v1/**")
            .withConfiguration(AutoConfigurations.of(
                org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration.class,
                org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration.class,
                org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration.class,
                org.springdoc.core.configuration.SpringDocConfiguration.class,
                org.springdoc.core.properties.SpringDocConfigProperties.class,
                org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration.class,
                org.springdoc.webmvc.core.configuration.MultipleOpenApiSupportConfiguration.class,
                org.springdoc.core.configuration.SpringDocSpecPropertiesConfiguration.class))
            .withUserConfiguration(Config.class)
            .run(ctx -> {
                assertThat(ctx).hasNotFailed();
                byte[] bytes = ctx.getBean(OpenApiWebMvcResource.class)
                    .openapiJson(new MockHttpServletRequest("GET", "/api/public/openapi.json"), "/api/public/openapi.json", Locale.ROOT);
                json[0] = new String(bytes, StandardCharsets.UTF_8);
            });
        return json[0];
    }

    @Test
    void documentaSoloLaApiPublicaConSuEsquemaDeSeguridad() {
        String doc = generar();

        assertThat(doc).contains("/api/public/v1/services", "/api/public/v1/barbers", "/api/public/v1/availability",
            "/api/public/v1/bookings", "/api/public/v1/bookings/{id}", "/api/public/v1/ping");
        assertThat(doc).doesNotContain("/api/v1/interno");
        assertThat(doc).contains("\"securitySchemes\"", "X-API-Key", "Idempotency-Key");
    }

    @Test
    void declaraLosCodigosDeErrorYLasCabecerasDeLimite() {
        String doc = generar();

        assertThat(doc).contains("\"401\"", "\"403\"", "\"429\"", "\"409\"", "\"422\"", "Retry-After", "X-RateLimit-Remaining");
    }
}
