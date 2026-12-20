package com.agente.atencion.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatoPrecioTest {

    @Test
    void usaLaMonedaDelNegocio() {
        assertThat(FormatoPrecio.formatear(400.0, "ARS")).isEqualTo("$400 ARS");
    }

    @Test
    void solesLlevanSuSimbolo() {
        assertThat(FormatoPrecio.formatear(35.0, "PEN")).isEqualTo("S/.35 PEN");
    }

    @Test
    void sinMonedaAsumeUyu() {
        assertThat(FormatoPrecio.formatear(400.0, null)).isEqualTo("$400 UYU");
        assertThat(FormatoPrecio.formatear(400.0, " ")).isEqualTo("$400 UYU");
    }

    @Test
    void redondeaYSeparaMilesComoLaLanding() {
        assertThat(FormatoPrecio.formatear(1199.6, "UYU")).isEqualTo("$1.200 UYU");
        assertThat(FormatoPrecio.formatear(12500.0, "ARS")).isEqualTo("$12.500 ARS");
    }

    @Test
    void sinPrecioNoInventaUno() {
        assertThat(FormatoPrecio.formatear(null, "UYU")).isEqualTo("precio a consultar");
    }
}
