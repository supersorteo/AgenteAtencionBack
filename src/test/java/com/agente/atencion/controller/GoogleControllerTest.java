package com.agente.atencion.controller;

import com.agente.atencion.service.google.GoogleConexionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleControllerTest {

    @Mock GoogleConexionService conexiones;

    private GoogleController controller;

    @BeforeEach
    void preparar() {
        controller = new GoogleController(conexiones, "http://localhost:4200");
    }

    @Test
    void sinSerAdminDelNegocioDa403() {
        assertThat(controller.autorizacion("sur", null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.desconectar("sur", null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(conexiones);
    }

    @Test
    void siElUsuarioCancelaVuelveAlPanelAvisando() {
        when(conexiones.negocioDelPedido("s1")).thenReturn(Optional.of("sur"));

        var respuesta = controller.retorno(null, "s1", "access_denied");

        assertThat(respuesta.getHeaders().getLocation())
            .hasToString("http://localhost:4200/sur/admin?google=cancelado");
    }

    @Test
    void conCodigoLoReenviaAlPanel() {
        when(conexiones.negocioDelPedido("s1")).thenReturn(Optional.of("sur"));

        var respuesta = controller.retorno("4/abc", "s1", null);

        assertThat(respuesta.getHeaders().getLocation().toString())
            .startsWith("http://localhost:4200/sur/admin?google_code=4%2Fabc&google_state=s1");
    }

    @Test
    void unStateDesconocidoNoLlegaAlPanel() {
        when(conexiones.negocioDelPedido("x")).thenReturn(Optional.empty());

        assertThat(controller.retorno("c", "x", null).getHeaders().getLocation())
            .hasToString("http://localhost:4200/?google=error");
    }
}
