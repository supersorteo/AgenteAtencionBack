package com.agente.atencion.service.google;

import com.agente.atencion.entity.GoogleConexion;
import com.agente.atencion.repository.GoogleConexionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleConexionServiceTest {

    @Mock GoogleConexionRepository conexiones;
    @Mock GoogleOAuthClient google;

    private final TokenCifrador cifrador = new TokenCifrador("clave-de-prueba");
    private GoogleConexionService service;
    private String state;

    @BeforeEach
    void preparar() {
        lenient().when(google.configurado()).thenReturn(true);
        lenient().when(google.urlDeAutorizacion(anyString())).thenAnswer(l -> l.getArgument(0));
        service = new GoogleConexionService(conexiones, google, cifrador);
        state = service.iniciar("sur", "ana");
    }

    @Test
    void conPermisoCompletoSeGuardaCifrado() {
        permiso("r1", GoogleOAuthClient.ALCANCE);

        service.completar("sur", "ana", "codigo", state);

        ArgumentCaptor<GoogleConexion> guardada = ArgumentCaptor.forClass(GoogleConexion.class);
        verify(conexiones).save(guardada.capture());
        assertThat(guardada.getValue().getTenantId()).isEqualTo("sur");
        assertThat(cifrador.descifrar(guardada.getValue().getRefreshToken())).isEqualTo("r1");
    }

    @Test
    void unStateInventadoSeRechaza() {
        rechaza("sur", "ana", "inventado");
    }

    @Test
    void elStateDeOtroNegocioOUsuarioSeRechaza() {
        rechaza("norte", "ana", state);
        rechaza("sur", "beto", state);
    }

    @Test
    void elStateSirveUnaSolaVez() {
        permiso("r1", GoogleOAuthClient.ALCANCE);
        service.completar("sur", "ana", "codigo", state);

        assertThatThrownBy(() -> service.completar("sur", "ana", "codigo", state))
            .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void siNoMarcoElPermisoDeCalendarioNoSeGuarda() {
        permiso("r1", "openid");

        assertThatThrownBy(() -> service.completar("sur", "ana", "codigo", state))
            .isInstanceOf(ResponseStatusException.class);
        verify(conexiones, never()).save(any());
    }

    @Test
    void laDemoNoSePuedeConectar() {
        assertThatThrownBy(() -> service.iniciar("barberia-demo", "admin"))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    }

    @Test
    void desconectarBorraAunqueGoogleFalle() {
        GoogleConexion conexion = new GoogleConexion();
        conexion.setRefreshToken(cifrador.cifrar("r1"));
        when(conexiones.findById("sur")).thenReturn(Optional.of(conexion));
        doThrow(new IllegalStateException("caído")).when(google).revocar("r1");

        service.desconectar("sur");

        verify(conexiones).delete(conexion);
    }

    private void permiso(String refresh, String scope) {
        when(google.canjear("codigo")).thenReturn(new GoogleOAuthClient.Permiso(refresh, scope));
    }

    private void rechaza(String tenantId, String usuario, String valor) {
        assertThatThrownBy(() -> service.completar(tenantId, usuario, "codigo", valor))
            .isInstanceOf(ResponseStatusException.class);
        verify(google, never()).canjear(anyString());
    }
}
