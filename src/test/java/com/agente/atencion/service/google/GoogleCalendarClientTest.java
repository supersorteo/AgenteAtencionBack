package com.agente.atencion.service.google;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleCalendarClientTest {

    private static final String URL = "https://www.googleapis.com/calendar/v3/calendars/primary/events";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer google = MockRestServiceServer.bindTo(builder).build();
    private final GoogleCalendarClient cliente = new GoogleCalendarClient(builder);

    @Test
    void mandaElIdentificadorElTokenYLaZonaHoraria() {
        google.expect(requestTo(URL))
            .andExpect(header("Authorization", "Bearer a1"))
            .andExpect(jsonPath("$.id").value("corteoabc"))
            .andExpect(jsonPath("$.start.dateTime").value("2026-12-20T10:00:00"))
            .andExpect(jsonPath("$.start.timeZone").value("America/Montevideo"))
            .andRespond(withSuccess());

        crear();

        google.verify();
    }

    @Test
    void siElEventoYaExisteSeDaPorCreado() {
        google.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.CONFLICT));

        assertThatCode(this::crear).doesNotThrowAnyException();
    }

    @Test
    void unErrorDeGoogleSePropagaParaReintentar() {
        google.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(this::crear).isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void borraPorIdentificadorYToleraQueYaNoEste() {
        google.expect(requestTo(URL + "/corteoabc"))
            .andExpect(method(HttpMethod.DELETE))
            .andRespond(withStatus(HttpStatus.GONE));

        assertThatCode(() -> cliente.borrar("a1", "corteoabc")).doesNotThrowAnyException();
        google.verify();
    }

    @Test
    void actualizaSoloElTitulo() {
        google.expect(requestTo(URL + "/corteoabc"))
            .andExpect(method(HttpMethod.PATCH))
            .andExpect(jsonPath("$.summary").value("Corte - Juan (con Ana)"))
            .andRespond(withSuccess());

        cliente.actualizarTitulo("a1", "corteoabc", "Corte - Juan (con Ana)");

        google.verify();
    }

    private void crear() {
        cliente.crear("a1", "corteoabc", "Corte - Juan", LocalDateTime.of(2026, 12, 20, 10, 0),
            LocalDateTime.of(2026, 12, 20, 10, 30), ZoneId.of("America/Montevideo"));
    }
}
