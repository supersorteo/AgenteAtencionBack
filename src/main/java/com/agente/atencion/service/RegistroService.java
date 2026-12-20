package com.agente.atencion.service;

import com.agente.atencion.dto.RegistroRequest;
import com.agente.atencion.dto.RegistroResponse;
import com.agente.atencion.entity.CodigoInvitacion;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.Usuario;
import com.agente.atencion.entity.CategoriaServicio;
import com.agente.atencion.repository.CategoriaServicioRepository;
import com.agente.atencion.repository.CodigoInvitacionRepository;
import com.agente.atencion.repository.NegocioConfigRepository;
import com.agente.atencion.repository.TenantRepository;
import com.agente.atencion.repository.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class RegistroService {

    private static final java.util.Set<String> SLUGS_RESERVADOS = java.util.Set.of(
        "system", "admin", "login", "registro", "mi-agenda", "superadmin", "pago", "api",
        "uploads", "assets", "images", "data", "categorias");

    private final TenantRepository tenantRepo;
    private final NegocioConfigRepository configRepo;
    private final UsuarioRepository usuarioRepo;
    private final PasswordEncoder encoder;
    private final CodigoInvitacionRepository codigoRepo;
    private final CategoriaServicioRepository categoriaRepo;
    private final TenantConfigService tenantConfigService;

    public RegistroService(TenantRepository tenantRepo, NegocioConfigRepository configRepo,
                           UsuarioRepository usuarioRepo, PasswordEncoder encoder,
                           CodigoInvitacionRepository codigoRepo,
                           CategoriaServicioRepository categoriaRepo,
                           TenantConfigService tenantConfigService) {
        this.tenantRepo = tenantRepo;
        this.configRepo = configRepo;
        this.usuarioRepo = usuarioRepo;
        this.encoder = encoder;
        this.codigoRepo = codigoRepo;
        this.categoriaRepo = categoriaRepo;
        this.tenantConfigService = tenantConfigService;
    }

    @Transactional
    public RegistroResponse registrar(RegistroRequest req) {
        CodigoInvitacion codigoEntidad;
        if (req.codigoInvitacion() == null || req.codigoInvitacion().isBlank()) {
            codigoEntidad = new CodigoInvitacion();
            codigoEntidad.setCodigo(generarCodigoTrialUnico());
            codigoEntidad.setTipo(com.agente.atencion.entity.TipoCodigo.PLAN_TRIAL);
            codigoEntidad.setUsado(false);
            codigoEntidad.setCreadoAt(LocalDateTime.now());
            codigoRepo.save(codigoEntidad);
        } else {
            codigoEntidad = resolverCodigo(req.codigoInvitacion());
        }
        validarCampos(req);

        String slug = generarSlug(req.nombreNegocio());
        if (slug.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El nombre del negocio no genera un identificador válido. Usá letras o números.");

        if (SLUGS_RESERVADOS.contains(slug))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Ese nombre no está disponible. Probá con uno diferente.");

        if (tenantRepo.existsById(slug))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Ya existe un negocio con ese nombre. Probá con uno diferente.");

        if (usuarioRepo.findByUsernameAndActivoTrue(req.username()).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Ese nombre de usuario ya está en uso.");

        Tenant tenant = new Tenant();
        tenant.setId(slug);
        tenant.setNombre(req.nombreNegocio());
        if (req.email() != null && !req.email().isBlank()) tenant.setEmail(req.email());
        tenant.setActivo(true);
        tenant.setFechaRegistro(java.time.LocalDate.now());
        tenant.setContexto("Sos el asistente virtual de " + req.nombreNegocio()
            + ". Ayudás a los clientes con información sobre servicios, precios y reservas de turnos."
            + " Siempre respondé de forma amable, breve y profesional.");
        tenantRepo.save(tenant);

        NegocioConfig config = new NegocioConfig();
        config.setTenantId(slug);
        config.setNombre(req.nombreNegocio());
        config.setTagline("Tu barbería online");
        String pais = "AR".equals(req.paisCodigo()) ? "AR" : "UY";
        config.setPaisCodigo(pais);
        config.setMoneda("AR".equals(pais) ? "ARS" : "UYU");
        config.setTimeZone("AR".equals(pais) ? "America/Argentina/Buenos_Aires" : "America/Montevideo");
        configRepo.save(config);

        Usuario admin = new Usuario();
        admin.setUsername(req.username());
        admin.setPassword(encoder.encode(req.password()));
        admin.setTenantId(slug);
        admin.setRol("ADMIN");
        admin.setActivo(true);
        usuarioRepo.save(admin);

        crearCategoriasDefecto(slug);

        codigoEntidad.setUsado(true);
        codigoEntidad.setUsadoPorUsername(req.username());
        codigoEntidad.setUsadoAt(LocalDateTime.now());
        if (codigoEntidad.getTipo() != null) {
            LocalDate vencimiento = codigoEntidad.getTipo().esTrial()
                ? LocalDate.now().plusDays(14)
                : LocalDate.now().plusMonths(codigoEntidad.getTipo().meses);
            codigoEntidad.setFechaVencimiento(vencimiento);
            tenant.setFechaVencimientoSuscripcion(vencimiento);
            tenant.setPlanTipo(codigoEntidad.getTipo());
        }
        // Fallback para códigos legacy sin tipo (tipo = null)
        if (tenant.getFechaVencimientoSuscripcion() == null) {
            tenant.setFechaVencimientoSuscripcion(LocalDate.now().plusDays(14));
        }
        if (req.planObjetivo() != null && !req.planObjetivo().isBlank()) {
            tenant.setPlanObjetivo(req.planObjetivo());
        }
        tenantRepo.save(tenant);
        codigoRepo.save(codigoEntidad);

        return new RegistroResponse(slug, req.username(), "/" + slug + "/admin",
            "¡Bienvenido! Tu barbería está lista.");
    }

    private void crearCategoriasDefecto(String tenantId) {
        String[][] defaults = {
            {"Corte",      "✂️", "1"},
            {"Barba",      "🪒", "2"},
            {"Combo",      "💈", "3"},
            {"Coloración", "🎨", "4"}
        };
        for (String[] d : defaults) {
            CategoriaServicio cat = new CategoriaServicio();
            cat.setTenantId(tenantId);
            cat.setNombre(d[0]);
            cat.setEmoji(d[1]);
            cat.setOrden(Integer.parseInt(d[2]));
            cat.setActivo(true);
            categoriaRepo.save(cat);
        }
    }

    private CodigoInvitacion resolverCodigo(String codigoStr) {
        if (codigoStr == null || codigoStr.isBlank())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Código de invitación requerido. Contactá al administrador para obtenerlo.");

        CodigoInvitacion c = codigoRepo.findWithLockByCodigo(codigoStr.trim().toUpperCase())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Código de invitación inválido. Contactá al administrador."));

        if (c.isUsado())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Este código ya fue utilizado. Solicitá uno nuevo al administrador.");

        // Códigos de renovación (con tenantId) no son válidos para registro
        if (c.getTenantId() != null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Código de invitación inválido. Contactá al administrador.");

        return c;
    }

    private void validarCampos(RegistroRequest req) {
        if (req.nombreNegocio() == null || req.nombreNegocio().isBlank()
                || req.nombreNegocio().length() < 2 || req.nombreNegocio().length() > 60)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El nombre del negocio debe tener entre 2 y 60 caracteres.");

        if (req.adminNombre() == null || req.adminNombre().isBlank()
                || req.adminNombre().length() < 2 || req.adminNombre().length() > 60)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Tu nombre debe tener entre 2 y 60 caracteres.");

        if (req.username() == null || req.username().isBlank()
                || req.username().length() < 3 || req.username().length() > 30
                || !req.username().matches("[a-zA-Z0-9._-]+"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El usuario debe tener 3-30 caracteres (letras, números, puntos, guiones, underscore).");

        if (req.password() == null || req.password().length() < 8)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La contraseña debe tener al menos 8 caracteres.");
    }

    @Transactional
    public void renovar(String slug, String codigoStr) {
        if (slug == null || slug.isBlank() || codigoStr == null || codigoStr.isBlank())
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Faltan campos requeridos.");

        CodigoInvitacion ci = codigoRepo.findWithLockByCodigo(codigoStr.trim().toUpperCase())
            .orElseThrow(() -> new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Código inválido."));

        // Bloquear si el código está reservado para otro tenant
        if (ci.getTenantId() != null && !ci.getTenantId().equals(slug))
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Código inválido.");
        if (ci.isUsado())
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "El código ya fue utilizado.");
        if (ci.getFechaVencimiento() != null && LocalDate.now().isAfter(ci.getFechaVencimiento()))
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "El código vencido.");

        Tenant t = tenantRepo.findById(slug)
            .orElseThrow(() -> new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Negocio no encontrado."));
        // No re-activar tenants desactivados por el superadmin (solo se puede renovar si está activo)
        if (!t.isActivo())
            throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Este negocio fue desactivado. Contactá al administrador.");
        LocalDate base = (t.getFechaVencimientoSuscripcion() != null
                          && t.getFechaVencimientoSuscripcion().isAfter(LocalDate.now()))
                          ? t.getFechaVencimientoSuscripcion() : LocalDate.now();
        t.setFechaVencimientoSuscripcion(base.plusDays(30));
        if (ci.getTipo() != null && !ci.getTipo().esTrial()) {
            t.setPlanTipo(ci.getTipo());
        }
        tenantRepo.save(t);

        ci.setUsado(true);
        ci.setUsadoAt(LocalDateTime.now());
        ci.setUsadoPorUsername(slug);
        codigoRepo.save(ci);
        olvidarNegocioTrasGuardar(slug);
    }

    // Antes del commit otra petición podría volver a guardar en caché el negocio todavía vencido
    private void olvidarNegocioTrasGuardar(String slug) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            tenantConfigService.evictTenant(slug);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                tenantConfigService.evictTenant(slug);
            }
        });
    }

    private String generarCodigoTrialUnico() {
        String candidato;
        do {
            candidato = "TRL-" + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 8).toUpperCase();
        } while (codigoRepo.existsByCodigo(candidato));
        return candidato;
    }

    String generarSlug(String nombre) {
        String result = Normalizer.normalize(nombre, Normalizer.Form.NFD)
            .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
            .toLowerCase()
            .replaceAll("[^a-z0-9\\s-]", "")
            .trim()
            .replaceAll("\\s+", "-")
            .replaceAll("-+", "-");
        return result.length() > 40 ? result.substring(0, 40) : result;
    }
}
