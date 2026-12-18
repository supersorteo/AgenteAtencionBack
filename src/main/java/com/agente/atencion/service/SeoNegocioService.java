package com.agente.atencion.service;

import com.agente.atencion.config.CacheConfig;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Servicio;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.ServicioRepository;
import com.agente.atencion.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class SeoNegocioService {

    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{1,60}");
    private static final int MAXIMO_SERVICIOS = 50;
    private static final int MAXIMO_BARBEROS = 30;

    private final TenantRepository tenants;
    private final NegocioConfigRepository configuraciones;
    private final ServicioRepository servicios;
    private final BarberoRepository barberos;
    private final String siteUrl;

    public SeoNegocioService(TenantRepository tenants, NegocioConfigRepository configuraciones,
                             ServicioRepository servicios, BarberoRepository barberos,
                             @Value("${app.site-url}") String siteUrl) {
        this.tenants = tenants;
        this.configuraciones = configuraciones;
        this.servicios = servicios;
        this.barberos = barberos;
        this.siteUrl = siteUrl.replaceAll("/+$", "");
    }

    // null = la barbería no existe o no es pública (demo, desactivada, vencida o sin configurar)
    @Cacheable(value = CacheConfig.SEO_PAGINA, key = "#slug", unless = "#result == null")
    public String html(String slug) {
        if (slug == null || !SLUG.matcher(slug).matches()) return null;
        Tenant tenant = tenants.findById(slug).orElse(null);
        if (tenant == null || !SitemapService.publicable(tenant)) return null;
        NegocioConfig cfg = configuraciones.findById(slug).orElse(null);
        if (cfg == null || vacio(cfg.getNombre())) return null;
        List<Servicio> listaServicios = servicios.findByTenantIdAndActivoTrue(slug).stream().limit(MAXIMO_SERVICIOS).toList();
        List<Barbero> listaBarberos = barberos.findByTenantIdAndActivoTrue(slug).stream().limit(MAXIMO_BARBEROS).toList();
        return construir(slug, cfg, listaServicios, listaBarberos);
    }

    private String construir(String slug, NegocioConfig cfg, List<Servicio> listaServicios, List<Barbero> listaBarberos) {
        String nombre = cfg.getNombre().trim();
        String url = siteUrl + "/" + slug;
        String titulo = nombre + " \u2014 Reservas Online";
        String descripcion = ("Reserv\u00e1 tu turno en " + nombre + " en segundos. Sin llamadas, sin esperas. "
            + (vacio(cfg.getTagline()) ? "" : cfg.getTagline().trim())).trim();
        String imagen = imagen(cfg);

        StringBuilder h = new StringBuilder("<!doctype html>\n<html lang=\"es\">\n<head>\n<meta charset=\"utf-8\">\n");
        h.append("<title>").append(esc(titulo)).append("</title>\n");
        h.append("<meta name=\"description\" content=\"").append(esc(descripcion)).append("\">\n");
        h.append("<link rel=\"canonical\" href=\"").append(esc(url)).append("\">\n");
        h.append("<meta property=\"og:type\" content=\"website\">\n");
        h.append("<meta property=\"og:site_name\" content=\"Corteo\">\n");
        h.append("<meta property=\"og:locale\" content=\"es_UY\">\n");
        h.append("<meta property=\"og:title\" content=\"").append(esc(titulo)).append("\">\n");
        h.append("<meta property=\"og:description\" content=\"").append(esc(descripcion)).append("\">\n");
        h.append("<meta property=\"og:url\" content=\"").append(esc(url)).append("\">\n");
        h.append("<meta property=\"og:image\" content=\"").append(esc(imagen)).append("\">\n");
        h.append("<meta name=\"twitter:card\" content=\"summary_large_image\">\n");
        h.append("<meta name=\"twitter:title\" content=\"").append(esc(titulo)).append("\">\n");
        h.append("<meta name=\"twitter:description\" content=\"").append(esc(descripcion)).append("\">\n");
        h.append("<meta name=\"twitter:image\" content=\"").append(esc(imagen)).append("\">\n");
        h.append("<script type=\"application/ld+json\">").append(jsonLd(nombre, url, descripcion, imagen, cfg, listaServicios)).append("</script>\n");
        h.append("</head>\n<body>\n");
        h.append("<h1>").append(esc(nombre)).append("</h1>\n");
        if (!vacio(cfg.getTagline())) h.append("<p>").append(esc(cfg.getTagline().trim())).append("</p>\n");
        if (!vacio(cfg.getDireccion())) h.append("<p>Direcci\u00f3n: ").append(esc(cfg.getDireccion().trim())).append("</p>\n");
        if (!vacio(cfg.getTelefono())) h.append("<p>Tel\u00e9fono: ").append(esc(cfg.getTelefono().trim())).append("</p>\n");
        for (String horario : List.of(nz(cfg.getHorario1()), nz(cfg.getHorario2()), nz(cfg.getHorario3()))) {
            if (!horario.isBlank()) h.append("<p>Horario: ").append(esc(horario.trim())).append("</p>\n");
        }
        if (!listaServicios.isEmpty()) {
            h.append("<h2>Servicios</h2>\n<ul>\n");
            for (Servicio s : listaServicios) {
                h.append("<li>").append(esc(nz(s.getNombre())));
                if (s.getPrecio() != null) h.append(" \u2014 ").append(esc(precio(s.getPrecio()))).append(' ').append(esc(nz(cfg.getMoneda())));
                if (s.getDuracionMinutos() != null) h.append(" (").append(s.getDuracionMinutos()).append(" min)");
                h.append("</li>\n");
            }
            h.append("</ul>\n");
        }
        if (!listaBarberos.isEmpty()) {
            h.append("<h2>Barberos</h2>\n<ul>\n");
            for (Barbero b : listaBarberos) h.append("<li>").append(esc(nz(b.getNombre()))).append("</li>\n");
            h.append("</ul>\n");
        }
        h.append("<p><a href=\"").append(esc(url)).append("\">Reservar turno online</a></p>\n");
        return h.append("</body>\n</html>\n").toString();
    }

    private String jsonLd(String nombre, String url, String descripcion, String imagen, NegocioConfig cfg, List<Servicio> listaServicios) {
        List<String> campos = new ArrayList<>();
        campos.add("\"@context\":\"https://schema.org\"");
        campos.add("\"@type\":\"BarberShop\"");
        campos.add("\"name\":" + json(nombre));
        campos.add("\"url\":" + json(url));
        campos.add("\"description\":" + json(descripcion));
        campos.add("\"image\":" + json(imagen));
        if (!vacio(cfg.getTelefono())) campos.add("\"telephone\":" + json(cfg.getTelefono().trim()));
        if (!vacio(cfg.getDireccion())) {
            campos.add("\"address\":{\"@type\":\"PostalAddress\",\"streetAddress\":" + json(cfg.getDireccion().trim()) + "}");
        }
        List<String> ofertas = new ArrayList<>();
        for (Servicio s : listaServicios) {
            if (vacio(s.getNombre()) || s.getPrecio() == null || vacio(cfg.getMoneda())) continue;
            ofertas.add("{\"@type\":\"Offer\",\"price\":" + json(precio(s.getPrecio()))
                + ",\"priceCurrency\":" + json(cfg.getMoneda().trim())
                + ",\"itemOffered\":{\"@type\":\"Service\",\"name\":" + json(s.getNombre().trim()) + "}}");
        }
        if (!ofertas.isEmpty()) {
            campos.add("\"hasOfferCatalog\":{\"@type\":\"OfferCatalog\",\"name\":\"Servicios\",\"itemListElement\":["
                + String.join(",", ofertas) + "]}");
        }
        return "{" + String.join(",", campos) + "}";
    }

    // Solo URLs absolutas: una ruta relativa apuntaría al backend y los rastreadores no la resolverían
    private String imagen(NegocioConfig cfg) {
        for (String candidata : new String[]{cfg.getHeroBgUrl(), cfg.getLogoUrl()}) {
            if (!vacio(candidata) && candidata.trim().startsWith("https://")) return candidata.trim();
        }
        return siteUrl + "/icons/corteo-512.png";
    }

    static String json(String valor) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '<', '>', '&', '\u2028', '\u2029' -> sb.append(String.format("\\u%04x", (int) c));
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    private static String precio(Double valor) {
        return BigDecimal.valueOf(valor).stripTrailingZeros().toPlainString();
    }

    private static String esc(String valor) {
        return HtmlUtils.htmlEscape(valor, "UTF-8");
    }

    private static String nz(String valor) {
        return valor == null ? "" : valor;
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
