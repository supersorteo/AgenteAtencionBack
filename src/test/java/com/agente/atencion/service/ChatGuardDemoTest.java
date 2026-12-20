package com.agente.atencion.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatGuardDemoTest {

    private static ChatGuard guardia() {
        return new ChatGuard(true, 5, 500, 60, 3, 30, 5_000, System::currentTimeMillis, 3, 2);
    }

    private static ChatGuard.Rechazo rechazo(ChatGuard g, String tenant, String cliente) {
        return assertThrows(ChatGuard.Rechazo.class, () -> g.ejecutar(tenant, cliente, () -> "x"));
    }

    @Test
    void laDemoTieneUnTopePorVisitanteMasBajoEInvitaARegistrarse() {
        ChatGuard g = guardia();
        g.ejecutar(SuscripcionService.DEMO_SLUG, "ip1", () -> "1");
        g.ejecutar(SuscripcionService.DEMO_SLUG, "ip1", () -> "2");

        ChatGuard.Rechazo r = rechazo(g, SuscripcionService.DEMO_SLUG, "ip1");

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, r.status());
        assertTrue(r.getMessage().contains("Registrá tu negocio"));
    }

    @Test
    void laDemoTieneUnTopeDiarioPropio() {
        ChatGuard g = guardia();
        g.ejecutar(SuscripcionService.DEMO_SLUG, "ip1", () -> "1");
        g.ejecutar(SuscripcionService.DEMO_SLUG, "ip2", () -> "2");
        g.ejecutar(SuscripcionService.DEMO_SLUG, "ip3", () -> "3");

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rechazo(g, SuscripcionService.DEMO_SLUG, "ip4").status());
    }

    @Test
    void unNegocioRealConservaSusTopes() {
        ChatGuard g = guardia();
        for (int i = 0; i < 10; i++) {
            assertEquals("ok", g.ejecutar("mi-barberia", "ip1", () -> "ok"));
        }
    }
}
