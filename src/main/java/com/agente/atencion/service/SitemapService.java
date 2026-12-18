package com.agente.atencion.service;

import com.agente.atencion.config.CacheConfig;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.regex.Pattern;

@Service
public class SitemapService {

    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{1,60}");

    private final TenantRepository tenants;
    private final NegocioConfigRepository configuraciones;
    private final String siteUrl;

    public SitemapService(TenantRepository tenants, NegocioConfigRepository configuraciones,
                          @Value("${app.site-url}") String siteUrl) {
        this.tenants = tenants;
        this.configuraciones = configuraciones;
        this.siteUrl = siteUrl.replaceAll("/+$", "");
    }

    @Cacheable(CacheConfig.SITEMAP)
    public String xml() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        agregar(xml, siteUrl + "/");
        tenants.findAll().stream()
            .filter(SitemapService::publicable)
            .filter(t -> tieneNegocio(t.getId()))
            .map(Tenant::getId)
            .sorted(Comparator.naturalOrder())
            .forEach(slug -> agregar(xml, siteUrl + "/" + slug));
        return xml.append("</urlset>\n").toString();
    }

    // La demo y los negocios desactivados o vencidos no deben aparecer en buscadores
    static boolean publicable(Tenant t) {
        return t.getId() != null
            && SLUG.matcher(t.getId()).matches()
            && !SuscripcionService.DEMO_SLUG.equals(t.getId())
            && SuscripcionService.estado(t) == SuscripcionService.EstadoAcceso.ACTIVO;
    }

    private boolean tieneNegocio(String tenantId) {
        return configuraciones.findById(tenantId)
            .map(NegocioConfig::getNombre)
            .filter(n -> !n.isBlank())
            .isPresent();
    }

    private static void agregar(StringBuilder xml, String url) {
        xml.append("  <url><loc>").append(escapar(url)).append("</loc></url>\n");
    }

    static String escapar(String v) {
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
