package com.agente.atencion.service.google;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleOAuthClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer google = MockRestServiceServer.bindTo(builder).build();
    private final GoogleOAuthClient cliente =
        new GoogleOAuthClient(builder, "id", "secreto", "http://localhost:8080/api/google/callback");

    @Test
    void canjeaElCodigoPorElPermiso() {
        google.expect(requestTo("https://oauth2.googleapis.com/token"))
            .andRespond(withSuccess("{\"refresh_token\":\"r1\",\"scope\":\"a b\"}", MediaType.APPLICATION_JSON));

        var permiso = cliente.canjear("codigo");

        assertThat(permiso.refreshToken()).isEqualTo("r1");
        assertThat(permiso.scope()).isEqualTo("a b");
    }

    @Test
    void unCodigoRechazadoPorGoogleDa502() {
        google.expect(requestTo("https://oauth2.googleapis.com/token"))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> cliente.canjear("codigo"))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("502");
    }

    @Test
    void unPermisoRevocadoSeDistingueDeUnaCaida() {
        google.expect(requestTo("https://oauth2.googleapis.com/token"))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"error\":\"invalid_grant\"}"));

        assertThatThrownBy(() -> cliente.renovar("r1")).isInstanceOf(PermisoRevocadoException.class);
    }

    @Test
    void laUrlDeAutorizacionPidePermisoSinConexionYLlevaElState() {
        assertThat(cliente.urlDeAutorizacion("abc"))
            .contains("access_type=offline", "prompt=consent", "state=abc", "calendar.events")
            .doesNotContain("secreto");
    }
}
