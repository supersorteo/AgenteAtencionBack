package com.agente.atencion.controller;

import com.agente.atencion.service.SeoNegocioService;
import com.agente.atencion.service.SitemapService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public")
public class SitemapController {

    private static final String CSP_SIN_SCRIPTS = "default-src 'none'; base-uri 'none'; frame-ancestors 'none'";

    private static final MediaType HTML_UTF8 = new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8);

    private final SitemapService sitemap;
    private final SeoNegocioService seo;

    public SitemapController(SitemapService sitemap, SeoNegocioService seo) {
        this.sitemap = sitemap;
        this.seo = seo;
    }

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() {
        return sitemap.xml();
    }

    @GetMapping(value = "/seo/{slug}", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> paginaParaRastreadores(@PathVariable String slug) {
        String html = seo.html(slug);
        if (html == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .header("X-Robots-Tag", "noindex")
                .header("Content-Security-Policy", CSP_SIN_SCRIPTS)
                .contentType(HTML_UTF8)
                .body("<!doctype html><html lang=\"es\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\"><title>No encontrada</title></head><body><h1>P\u00e1gina no encontrada</h1></body></html>");
        }
        return ResponseEntity.ok()
            .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
            .header("Vary", "User-Agent")
            .header("Content-Security-Policy", CSP_SIN_SCRIPTS)
            .contentType(HTML_UTF8)
            .body(html);
    }
}
