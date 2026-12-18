package com.agente.atencion.controller;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.security.UsuarioAutenticado;
import com.agente.atencion.service.ApiKeyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegracionControllerTest {

    @Mock ApiKeyService claves;

    private IntegracionController controller;

    @BeforeEach
    void preparar() {
        controller = new IntegracionController(claves);
    }

    private static Authentication como(String rol, String tenant) {
        return new UsernamePasswordAuthenticationToken(new UsuarioAutenticado("admin", rol, tenant, null), null, List.of());
    }

    private static ApiKey clave() {
        ApiKey c = new ApiKey();
        c.setId(3L);
        c.setTenantId("sur");
        c.setNombre("Mi sistema");
        c.setPrefijo("crt_live_AbCd");
        c.setKeyHash("hash-secreto");
        c.setActiva(true);
        c.setCreadaAt(LocalDateTime.of(2026, 12, 18, 10, 0));
        return c;
    }

    @Test
    void sinSerAdminDelNegocioDa403EnTodo() {
        var otro = como("ADMIN", "norte");
        var barbero = como("BARBERO", "sur");

        assertThat(controller.listar("sur", null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.listar("sur", otro).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.crear("sur", new IntegracionController.CrearClaveRequest("x"), barbero).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.revocar("sur", 3L, otro).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(claves);
    }

    @Test
    void crearDevuelveElValorUnaSolaVezYSinHash() {
        when(claves.crear("sur", "Mi sistema")).thenReturn(new ApiKeyService.ClaveCreada(clave(), "crt_live_valorcompleto"));

        var r = controller.crear("sur", new IntegracionController.CrearClaveRequest("Mi sistema"), como("ADMIN", "sur"));

        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(r.getHeaders().getFirst("Cache-Control")).isEqualTo("no-store");
        assertThat(r.getBody().valor()).isEqualTo("crt_live_valorcompleto");
        assertThat(r.getBody().clave().toString()).doesNotContain("hash-secreto");
    }

    @Test
    void listarNoIncluyeElValorNiElHash() {
        when(claves.listar("sur")).thenReturn(List.of(clave()));

        var r = controller.listar("sur", como("ADMIN", "sur"));

        assertThat(r.getBody()).hasSize(1);
        assertThat(r.getBody().get(0).prefijo()).isEqualTo("crt_live_AbCd");
        assertThat(r.getBody().toString()).doesNotContain("hash-secreto");
    }

    @Test
    void revocarUsaElNegocioDelAdmin() {
        var r = controller.revocar("sur", 3L, como("ADMIN", "sur"));

        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(claves).revocar("sur", 3L);
    }
}
