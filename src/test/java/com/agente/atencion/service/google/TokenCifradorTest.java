package com.agente.atencion.service.google;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenCifradorTest {

    private final TokenCifrador cifrador = new TokenCifrador("clave-de-prueba");

    @Test
    void loCifradoSeRecuperaYNoSeRepite() {
        String uno = cifrador.cifrar("refresh-123");
        String otro = cifrador.cifrar("refresh-123");

        assertThat(uno).doesNotContain("refresh-123").isNotEqualTo(otro);
        assertThat(cifrador.descifrar(uno)).isEqualTo("refresh-123");
    }

    @Test
    void conOtraClaveNoSeDescifra() {
        String cifrado = cifrador.cifrar("refresh-123");

        assertThatThrownBy(() -> new TokenCifrador("otra-clave").descifrar(cifrado))
            .isInstanceOf(IllegalStateException.class);
    }
}
