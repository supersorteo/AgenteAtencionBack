package com.agente.atencion.controller;

import com.agente.atencion.service.SeoNegocioService;
import com.agente.atencion.service.SitemapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SitemapControllerTest {

    private MockMvc mvc;
    private SeoNegocioService seo;

    @BeforeEach
    void preparar() {
        SitemapService servicio = mock(SitemapService.class);
        when(servicio.xml()).thenReturn("<urlset></urlset>");
        seo = mock(SeoNegocioService.class);
        when(seo.html("sur")).thenReturn("<html>sur</html>");
        mvc = MockMvcBuilders.standaloneSetup(new SitemapController(servicio, seo)).build();
    }

    @Test
    void paginaPublicaDevuelveHtmlEnCache() throws Exception {
        mvc.perform(get("/api/v1/public/seo/sur"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/html"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=300")))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Vary", "User-Agent"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("default-src 'none'")))
            .andExpect(content().string("<html>sur</html>"));
    }

    @Test
    void barberiaNoPublicaDa404ConNoindex() throws Exception {
        mvc.perform(get("/api/v1/public/seo/otra"))
            .andExpect(status().isNotFound())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Robots-Tag", "noindex"));
    }

    @Test
    void respondeXml() throws Exception {
        mvc.perform(get("/api/v1/public/sitemap.xml"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("application/xml"))
            .andExpect(content().string("<urlset></urlset>"));
    }
}
