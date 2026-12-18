package com.agente.atencion.service;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Servicio;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.repository.TenantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeoNegocioServiceTest {

    private TenantRepository tenants;
    private NegocioConfigRepository configs;
    private ServicioRepository servicios;
    private BarberoRepository barberos;
    private SeoNegocioService service;

    @BeforeEach
    void preparar() {
        tenants = mock(TenantRepository.class);
        configs = mock(NegocioConfigRepository.class);
        servicios = mock(ServicioRepository.class);
        barberos = mock(BarberoRepository.class);
        service = new SeoNegocioService(tenants, configs, servicios, barberos, "https://corteo.example");
    }

    private void tenant(String id, boolean activo, LocalDate vence) {
        Tenant t = new Tenant();
        t.setId(id);
        t.setActivo(activo);
        t.setFechaVencimientoSuscripcion(vence);
        when(tenants.findById(id)).thenReturn(Optional.of(t));
    }

    private NegocioConfig config(String id, String nombre) {
        NegocioConfig c = new NegocioConfig();
        c.setTenantId(id);
        c.setNombre(nombre);
        c.setMoneda("UYU");
        when(configs.findById(id)).thenReturn(Optional.of(c));
        return c;
    }

    private Servicio servicio(String nombre, double precio, int minutos) {
        Servicio s = new Servicio();
        s.setNombre(nombre);
        s.setPrecio(precio);
        s.setDuracionMinutos(minutos);
        return s;
    }

    @Test
    void barberiaActivaGeneraMetasCanonicalYDatosEstructurados() {
        tenant("sur", true, null);
        NegocioConfig c = config("sur", "Barber\u00eda Sur");
        c.setTagline("El mejor corte");
        c.setDireccion("18 de Julio 1234");
        c.setTelefono("099123456");
        c.setHeroBgUrl("https://res.cloudinary.com/x/portada.jpg");
        when(servicios.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(servicio("Corte", 450.0, 30)));
        Barbero b = new Barbero();
        b.setNombre("Pedro");
        when(barberos.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(b));

        String html = service.html("sur");

        assertThat(html).contains("<title>Barber\u00eda Sur \u2014 Reservas Online</title>",
            "<link rel=\"canonical\" href=\"https://corteo.example/sur\">",
            "<meta property=\"og:image\" content=\"https://res.cloudinary.com/x/portada.jpg\">",
            "\"@type\":\"BarberShop\"", "\"streetAddress\":\"18 de Julio 1234\"",
            "\"price\":\"450\"", "\"priceCurrency\":\"UYU\"",
            "<h1>Barber\u00eda Sur</h1>", "Corte \u2014 450 UYU (30 min)", "<li>Pedro</li>");
    }

    @Test
    void sinImagenAbsolutaUsaElLogoPorDefecto() {
        tenant("sur", true, null);
        NegocioConfig c = config("sur", "Sur");
        c.setHeroBgUrl("/uploads/portada.jpg");
        when(servicios.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of());
        when(barberos.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of());

        assertThat(service.html("sur")).contains("content=\"https://corteo.example/icons/corteo-512.png\"");
    }

    @Test
    void noPublicaDemoDesactivadasVencidasNiSinConfiguracion() {
        tenant(SuscripcionService.DEMO_SLUG, true, null);
        config(SuscripcionService.DEMO_SLUG, "Demo");
        tenant("apagada", false, null);
        config("apagada", "Apagada");
        tenant("vencida", true, LocalDate.now().minusDays(30));
        config("vencida", "Vencida");
        tenant("vacia", true, null);
        when(configs.findById("vacia")).thenReturn(Optional.empty());
        when(tenants.findById("no-existe")).thenReturn(Optional.empty());

        assertThat(service.html(SuscripcionService.DEMO_SLUG)).isNull();
        assertThat(service.html("apagada")).isNull();
        assertThat(service.html("vencida")).isNull();
        assertThat(service.html("vacia")).isNull();
        assertThat(service.html("no-existe")).isNull();
    }

    @Test
    void identificadoresInvalidosNoTocanLaBaseDeDatos() {
        assertThat(service.html("../etc")).isNull();
        assertThat(service.html("Con Espacio")).isNull();
        assertThat(service.html(null)).isNull();
        org.mockito.Mockito.verifyNoInteractions(tenants);
    }

    @Test
    void escapaHtmlYJsonDeTextosEscritosPorElNegocio() {
        tenant("sur", true, null);
        NegocioConfig c = config("sur", "<script>alert(1)</script> & \"Sur\"");
        c.setTagline("</script><img src=x onerror=alert(2)>");
        when(servicios.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(servicio("Corte <b>", 100.5, 20)));
        when(barberos.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of());

        String html = service.html("sur");

        assertThat(html).doesNotContain("<script>alert", "<img src=x", "<b>");
        assertThat(html.split("<script", -1)).hasSize(2);
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;", "\"price\":\"100.5\"");
    }

    @Test
    void noExponeCorreosNiDatosPrivados() {
        tenant("sur", true, null);
        NegocioConfig c = config("sur", "Sur");
        c.setEmail("privado@local.com");
        when(servicios.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of());
        Barbero b = new Barbero();
        b.setNombre("Pedro");
        b.setEmail("pedro@privado.com");
        when(barberos.findByTenantIdAndActivoTrue("sur")).thenReturn(List.of(b));

        assertThat(service.html("sur")).doesNotContain("privado@local.com", "pedro@privado.com");
    }

    @Test
    void jsonEscapaComillasBarrasSaltosYEtiquetas() {
        assertThat(SeoNegocioService.json("a\"b\\c\nd</script>&"))
            .isEqualTo("\"a\\\"b\\\\c\\nd\\u003c/script\\u003e\\u0026\"");
    }
}
