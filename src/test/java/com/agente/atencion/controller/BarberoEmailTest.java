package com.agente.atencion.controller;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.security.UsuarioAutenticado;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BarberoEmailTest {

    @Mock BarberoRepository barberoRepository;
    @InjectMocks BarberoController controller;

    private Authentication token(String rol, String tenant, Long barberoId) {
        return new UsernamePasswordAuthenticationToken(new UsuarioAutenticado("u", rol, tenant, barberoId), null, List.of());
    }

    private Barbero barbero(String tenant) {
        Barbero b = new Barbero();
        b.setId(3L);
        b.setTenantId(tenant);
        b.setNombre("Pedro");
        b.setEmail("pedro@mail.com");
        return b;
    }

    @Test
    void elEmailNuncaSaleEnLaRespuestaPublica() throws Exception {
        String json = new ObjectMapper().writeValueAsString(barbero("sur"));

        assertThat(json).contains("Pedro").doesNotContain("pedro@mail.com").doesNotContain("email");
    }

    @Test
    void sinSesionNoSeLee() {
        assertThat(controller.emailDeBarbero("sur", 3L, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.miEmail("sur", null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void elAdminDeOtraBarberiaNoLee() {
        assertThat(controller.emailDeBarbero("sur", 3L, token("ADMIN", "norte", null)).getStatusCode())
            .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void elAdminLeeElEmailDeSuBarbero() {
        when(barberoRepository.findById(3L)).thenReturn(Optional.of(barbero("sur")));

        var r = controller.emailDeBarbero("sur", 3L, token("ADMIN", "sur", null));

        assertThat(r.getBody()).containsEntry("email", "pedro@mail.com");
    }

    @Test
    void noSeLeeElEmailDeUnBarberoDeOtraBarberia() {
        when(barberoRepository.findById(3L)).thenReturn(Optional.of(barbero("norte")));

        assertThat(controller.emailDeBarbero("sur", 3L, token("ADMIN", "sur", null)).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void elAdminGuardaYUnTextoVacioLoBorra() {
        Barbero b = barbero("sur");
        when(barberoRepository.findById(3L)).thenReturn(Optional.of(b));

        controller.guardarEmailDeBarbero("sur", 3L, new BarberoController.EmailRequest("  ana@mail.com "), token("ADMIN", "sur", null));
        assertThat(b.getEmail()).isEqualTo("ana@mail.com");

        controller.guardarEmailDeBarbero("sur", 3L, new BarberoController.EmailRequest(" "), token("ADMIN", "sur", null));
        assertThat(b.getEmail()).isNull();
    }

    @Test
    void laDemoNoGuardaEmails() {
        assertThat(controller.guardarEmailDeBarbero("barberia-demo", 3L, new BarberoController.EmailRequest("a@b.com"),
            token("ADMIN", "barberia-demo", null)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(barberoRepository, never()).save(any());
    }

    @Test
    void unBarberoSoloEditaElSuyo() {
        Barbero b = barbero("sur");
        when(barberoRepository.findById(3L)).thenReturn(Optional.of(b));

        controller.guardarMiEmail("sur", new BarberoController.EmailRequest("yo@mail.com"), token("BARBERO", "sur", 3L));

        assertThat(b.getEmail()).isEqualTo("yo@mail.com");
        assertThat(controller.guardarMiEmail("sur", new BarberoController.EmailRequest("x@mail.com"),
            token("BARBERO", "norte", 3L)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(controller.guardarMiEmail("sur", new BarberoController.EmailRequest("x@mail.com"),
            token("ADMIN", "sur", null)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
