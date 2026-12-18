package com.agente.atencion.security;

import com.agente.atencion.controller.publicapi.PublicPingController;
import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.service.ApiKeyService;
import com.agente.atencion.service.SuscripcionService;
import com.agente.atencion.service.TenantConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiKeyFilterTest {

    private static final String VALIDA = "crt_live_" + "A".repeat(43);

    private ApiKeyService claves;
    private TenantConfigService tenants;
    private MockMvc mvc;

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void preparar() {
        claves = mock(ApiKeyService.class);
        tenants = mock(TenantConfigService.class);
        var filtro = new ApiKeyFilter(claves, tenants, new ApiRateLimiter());
        mvc = MockMvcBuilders.standaloneSetup(new PublicPingController()).addFilters(filtro).build();
    }

    private void claveDe(String tenantId, Long id) {
        ApiKey k = new ApiKey();
        k.setId(id);
        k.setTenantId(tenantId);
        k.setNombre("Sitio web");
        when(claves.validar(VALIDA)).thenReturn(Optional.of(k));
    }

    private void tenant(String id, boolean activo, LocalDate vence) {
        Tenant t = new Tenant();
        t.setId(id);
        t.setActivo(activo);
        t.setFechaVencimientoSuscripcion(vence);
        when(tenants.getTenant(id)).thenReturn(t);
    }

    @Test
    void conClaveValidaDeduceLaBarberiaYMuestraElLimite() throws Exception {
        claveDe("sur", 1L);
        tenant("sur", true, null);

        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.barberia").value("sur"))
            .andExpect(jsonPath("$.clave").value("Sitio web"))
            .andExpect(header().string("X-RateLimit-Limit", "60"))
            .andExpect(header().string("X-RateLimit-Remaining", "59"));
    }

    @Test
    void sinClaveOClaveInvalidaDa401Igual() throws Exception {
        when(claves.validar(any())).thenReturn(Optional.empty());

        mvc.perform(get("/api/public/v1/ping"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(header().string("WWW-Authenticate", "ApiKey"));
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", "crt_live_inventada"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Clave de API ausente o inválida."));
    }

    @Test
    void barberiaDemoDesactivadaVencidaOInexistenteDan403() throws Exception {
        claveDe(SuscripcionService.DEMO_SLUG, 1L);
        tenant(SuscripcionService.DEMO_SLUG, true, null);
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isForbidden());

        claveDe("apagada", 2L);
        tenant("apagada", false, null);
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isForbidden());

        claveDe("vencida", 3L);
        tenant("vencida", true, LocalDate.now().minusDays(30));
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isForbidden());

        claveDe("fantasma", 4L);
        when(tenants.getTenant("fantasma")).thenReturn(null);
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isForbidden());
    }

    @Test
    void superadoElLimiteDeLecturasDa429ConRetryAfter() throws Exception {
        claveDe("sur", 1L);
        tenant("sur", true, null);

        for (int i = 0; i < ApiRateLimiter.LIMITE_LECTURAS; i++) {
            mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"))
            .andExpect(header().string("X-RateLimit-Remaining", "0"))
            .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void lasEscriturasTienenSuPropioLimiteMasBajo() throws Exception {
        claveDe("sur", 1L);
        tenant("sur", true, null);

        for (int i = 0; i < ApiRateLimiter.LIMITE_ESCRITURAS; i++) {
            mvc.perform(post("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("X-RateLimit-Limit", "10"));
        }
        mvc.perform(post("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isTooManyRequests());
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isOk());
    }

    @Test
    void elLimiteEsPorClaveYUnaClaveNoAfectaALaOtra() throws Exception {
        claveDe("sur", 1L);
        tenant("sur", true, null);
        for (int i = 0; i < ApiRateLimiter.LIMITE_LECTURAS; i++) {
            mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA));
        }
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isTooManyRequests());

        claveDe("sur", 2L);
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", VALIDA)).andExpect(status().isOk());
    }

    @Test
    void demasiadosIntentosConClaveInvalidaSeFrenanPorIp() throws Exception {
        when(claves.validar(any())).thenReturn(Optional.empty());

        for (int i = 0; i < ApiRateLimiter.LIMITE_FALLOS_POR_IP; i++) {
            mvc.perform(get("/api/public/v1/ping").header("X-API-Key", "mala")).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", "mala"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "60"));
    }

    @Test
    void laClaveValidaConcedeLaAutoridadQueExigeLaCadenaDeSeguridad() throws Exception {
        claveDe("sur", 1L);
        tenant("sur", true, null);
        var filtro = new ApiKeyFilter(claves, tenants, new ApiRateLimiter());
        var req = new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/public/v1/ping");
        req.addHeader("X-API-Key", VALIDA);
        var res = new org.springframework.mock.web.MockHttpServletResponse();
        String[] autoridad = new String[1];

        filtro.doFilter(req, res, (rq, rs) -> autoridad[0] = SecurityContextHolder.getContext().getAuthentication()
            .getAuthorities().iterator().next().getAuthority());

        org.assertj.core.api.Assertions.assertThat(autoridad[0]).isEqualTo(ApiKeyFilter.AUTORIDAD);
    }

    @Test
    void unaClaveRechazadaNuncaDejaAutenticacion() throws Exception {
        when(claves.validar(any())).thenReturn(Optional.empty());

        mvc.perform(get("/api/public/v1/ping").header("X-API-Key", "mala")).andExpect(status().isUnauthorized());

        org.assertj.core.api.Assertions.assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void sinElAtributoDelFiltroElControladorNiegaEnVezDeFallar() throws Exception {
        var directo = MockMvcBuilders.standaloneSetup(new PublicPingController()).build();

        directo.perform(get("/api/public/v1/ping")).andExpect(status().isUnauthorized());
    }

    @Test
    void otrasRutasNoPasanPorElFiltro() throws Exception {
        mvc.perform(get("/api/v1/otra-cosa")).andExpect(status().isNotFound());
        org.mockito.Mockito.verifyNoInteractions(claves);
    }
}
