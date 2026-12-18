package com.agente.atencion.service;

import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SitemapServiceTest {

    private TenantRepository tenants;
    private NegocioConfigRepository configs;
    private SitemapService service;

    @BeforeEach
    void preparar() {
        tenants = mock(TenantRepository.class);
        configs = mock(NegocioConfigRepository.class);
        service = new SitemapService(tenants, configs, "https://corteo.example/");
    }

    private Tenant tenant(String id, boolean activo, LocalDate vence) {
        Tenant t = new Tenant();
        t.setId(id);
        t.setActivo(activo);
        t.setFechaVencimientoSuscripcion(vence);
        return t;
    }

    private void conNegocio(String id, String nombre) {
        NegocioConfig c = new NegocioConfig();
        c.setTenantId(id);
        c.setNombre(nombre);
        when(configs.findById(id)).thenReturn(Optional.of(c));
    }

    @Test
    void sinBarberiasSoloListaLaPortada() {
        when(tenants.findAll()).thenReturn(List.of());

        String xml = service.xml();

        assertThat(xml).contains("<loc>https://corteo.example/</loc>").doesNotContain("<loc>https://corteo.example/b");
        assertThat(xml).startsWith("<?xml").endsWith("</urlset>\n");
    }

    @Test
    void incluyeLasBarberiasActivasConNegocioConfigurado() {
        LocalDate futuro = LocalDate.now().plusDays(10);
        when(tenants.findAll()).thenReturn(List.of(tenant("zeta", true, futuro), tenant("alfa", true, null)));
        conNegocio("zeta", "Zeta");
        conNegocio("alfa", "Alfa");

        String xml = service.xml();

        assertThat(xml).contains("<loc>https://corteo.example/alfa</loc>", "<loc>https://corteo.example/zeta</loc>");
        assertThat(xml.indexOf("/alfa")).isLessThan(xml.indexOf("/zeta"));
    }

    @Test
    void excluyeDemoDesactivadasVencidasYSinConfiguracion() {
        LocalDate vencida = LocalDate.now().minusDays(30);
        when(tenants.findAll()).thenReturn(List.of(
            tenant(SuscripcionService.DEMO_SLUG, true, null),
            tenant("apagada", false, null),
            tenant("vencida", true, vencida),
            tenant("sin-config", true, null),
            tenant("sin-nombre", true, null)));
        conNegocio(SuscripcionService.DEMO_SLUG, "Demo");
        conNegocio("apagada", "Apagada");
        conNegocio("vencida", "Vencida");
        conNegocio("sin-nombre", " ");
        when(configs.findById("sin-config")).thenReturn(Optional.empty());

        String xml = service.xml();

        assertThat(xml).doesNotContain("demo", "apagada", "vencida", "sin-config", "sin-nombre");
    }

    @Test
    void descartaIdentificadoresQueNoSonUnSlugValido() {
        when(tenants.findAll()).thenReturn(List.of(tenant("Mala&<Id>", true, null), tenant("con espacio", true, null)));
        conNegocio("Mala&<Id>", "X");
        conNegocio("con espacio", "X");

        String xml = service.xml();

        assertThat(xml).doesNotContain("Mala", "espacio", "&<");
    }

    @Test
    void escapaLosCaracteresEspecialesDelXml() {
        assertThat(SitemapService.escapar("a&b<c>\"d'")).isEqualTo("a&amp;b&lt;c&gt;&quot;d&apos;");
    }
}
