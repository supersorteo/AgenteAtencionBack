package com.agente.atencion.controller;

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

    @BeforeEach
    void preparar() {
        SitemapService servicio = mock(SitemapService.class);
        when(servicio.xml()).thenReturn("<urlset></urlset>");
        mvc = MockMvcBuilders.standaloneSetup(new SitemapController(servicio)).build();
    }

    @Test
    void respondeXml() throws Exception {
        mvc.perform(get("/api/v1/public/sitemap.xml"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("application/xml"))
            .andExpect(content().string("<urlset></urlset>"));
    }
}
