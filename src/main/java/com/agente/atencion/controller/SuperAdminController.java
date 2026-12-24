package com.agente.atencion.controller;

import com.agente.atencion.dto.GenerarCodigosRequest;
import com.agente.atencion.dto.TenantResumen;
import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.CodigoInvitacion;
import com.agente.atencion.entity.HorarioBarbero;
import com.agente.atencion.entity.HorarioNegocio;
import com.agente.atencion.entity.PlanPrecio;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.entity.Usuario;
import com.agente.atencion.repository.*;
import jakarta.validation.Valid;
import com.agente.atencion.security.AuthCacheService;
import com.agente.atencion.service.CloudinaryService;
import com.agente.atencion.service.DemoResetService;
import com.agente.atencion.service.SuscripcionService;
import com.agente.atencion.service.TenantConfigService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import org.springframework.cache.annotation.CacheEvict;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/superadmin")
public class SuperAdminController {

    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RND = new SecureRandom();
    private static final int LONGITUD_CODIGO = 12;
    private static final String DEMO_SLUG = "barberia-demo";
    private static final Path UPLOADS_DIR = Path.of("./uploads").toAbsolutePath().normalize();

    private static void borrarArchivoLocal(String urlRelativa) {
        if (urlRelativa == null || !urlRelativa.startsWith("/uploads/")) return;
        try {
            Path nombre = Path.of(urlRelativa).getFileName();
            if (nombre == null) return;
            Path objetivo = UPLOADS_DIR.resolve(nombre).normalize();
            if (!objetivo.startsWith(UPLOADS_DIR)) return;
            Files.deleteIfExists(objetivo);
        } catch (Exception ignored) {}
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.agente.atencion.service.DemoCredencialService demoCredenciales;

    @org.springframework.beans.factory.annotation.Autowired
    private DemoResetService demoResetService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.agente.atencion.service.google.GoogleConexionService googleConexiones;

    @org.springframework.beans.factory.annotation.Autowired
    private com.agente.atencion.service.TenantClockService tenantClockService;

    @Value("${app.demo.reset-token:}")
    private String demoResetToken;

    private final TenantRepository tenantRepo;
    private final UsuarioRepository usuarioRepo;
    private final CodigoInvitacionRepository codigoRepo;
    private final PlanPrecioRepository planPrecioRepo;
    private final BarberoRepository barberoRepo;
    private final HorarioBarberoRepository horarioRepo;
    private final HorarioNegocioRepository horarioNegocioRepo;
    private final BloqueoHorarioRepository bloqueoRepo;
    private final TurnoRepository turnoRepo;
    private final ServicioRepository servicioRepo;
    private final CategoriaServicioRepository categoriaServicioRepo;
    private final GaleriaRepository galeriaRepo;
    private final NegocioConfigRepository negocioConfigRepo;
    private final com.agente.atencion.repository.ClienteNotaRepository clienteNotaRepo;
    private final CloudinaryService cloudinaryService;
    private final PasswordEncoder encoder;
    private final SuscripcionService suscripcionService;
    private final TenantConfigService tenantConfigService;
    private final AuthCacheService authCache;

    public SuperAdminController(TenantRepository tenantRepo, UsuarioRepository usuarioRepo,
                                CodigoInvitacionRepository codigoRepo, PlanPrecioRepository planPrecioRepo,
                                BarberoRepository barberoRepo,
                                HorarioBarberoRepository horarioRepo, HorarioNegocioRepository horarioNegocioRepo,
                                BloqueoHorarioRepository bloqueoRepo,
                                TurnoRepository turnoRepo, ServicioRepository servicioRepo,
                                CategoriaServicioRepository categoriaServicioRepo,
                                GaleriaRepository galeriaRepo, NegocioConfigRepository negocioConfigRepo,
                                com.agente.atencion.repository.ClienteNotaRepository clienteNotaRepo,
                                CloudinaryService cloudinaryService, PasswordEncoder encoder,
                                SuscripcionService suscripcionService, TenantConfigService tenantConfigService,
                                AuthCacheService authCache) {
        this.authCache = authCache;
        this.suscripcionService = suscripcionService;
        this.tenantConfigService = tenantConfigService;
        this.tenantRepo = tenantRepo;
        this.usuarioRepo = usuarioRepo;
        this.codigoRepo = codigoRepo;
        this.planPrecioRepo = planPrecioRepo;
        this.barberoRepo = barberoRepo;
        this.horarioRepo = horarioRepo;
        this.horarioNegocioRepo = horarioNegocioRepo;
        this.bloqueoRepo = bloqueoRepo;
        this.turnoRepo = turnoRepo;
        this.servicioRepo = servicioRepo;
        this.categoriaServicioRepo = categoriaServicioRepo;
        this.galeriaRepo = galeriaRepo;
        this.negocioConfigRepo = negocioConfigRepo;
        this.clienteNotaRepo = clienteNotaRepo;
        this.cloudinaryService = cloudinaryService;
        this.encoder = encoder;
    }

    @GetMapping("/resumen")
    public Map<String, Object> getResumen() {
        // 1 query for tenants, 1 count query for admins, 1 count query for codes
        List<Tenant> tenants = tenantRepo.findAll().stream()
            .filter(t -> !DEMO_SLUG.equals(t.getId()) && !"system".equals(t.getId()))
            .toList();
        long total = tenants.size();
        long activos = tenants.stream().filter(Tenant::isActivo).count();
        long admins = usuarioRepo.countByRolAndActivoTrue("ADMIN");
        long codigosDisponibles = codigoRepo.countByUsado(false);
        return Map.of(
            "totalTenants", total,
            "tenantActivos", activos,
            "totalAdmins", admins,
            "codigosDisponibles", codigosDisponibles
        );
    }

    @GetMapping("/tenants")
    public List<TenantResumen> getTenants() {
        // 1 query for all tenants + 1 query for all admins (eliminates N+1)
        Map<String, String> adminByTenant = usuarioRepo.findByRolAndActivoTrue("ADMIN").stream()
            .collect(Collectors.toMap(
                u -> u.getTenantId(),
                u -> u.getUsername(),
                (a, b) -> a   // keep first if multiple admins per tenant
            ));

        return tenantRepo.findAll().stream()
            .filter(t -> !"system".equals(t.getId()))
            .map(t -> new TenantResumen(
                t.getId(),
                t.getNombre(),
                t.isActivo(),
                adminByTenant.getOrDefault(t.getId(), "—"),
                t.getFechaRegistro(),
                t.getFechaVencimientoSuscripcion(),
                t.getPlanTipo() != null ? t.getPlanTipo().name() : null
            ))
            .toList();
    }

    @PatchMapping("/tenants/{slug}/toggle")
    public ResponseEntity<?> toggleTenant(@PathVariable String slug) {
        if (DEMO_SLUG.equals(slug))
            return ResponseEntity.badRequest()
                .body(Map.of("error", "La barbería demo no se puede desactivar."));

        return tenantRepo.findById(slug)
            .map(t -> {
                t.setActivo(!t.isActivo());
                tenantRepo.save(t);
                tenantConfigService.evictTenant(slug);
                return ResponseEntity.ok(Map.of("activo", t.isActivo(), "slug", slug));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/codigos/generar")
    public ResponseEntity<?> generarCodigos(@RequestBody @Valid GenerarCodigosRequest req) {
        List<Map<String, Object>> generados = new ArrayList<>();
        for (int i = 0; i < req.cantidad(); i++) {
            String code;
            do { code = generarCodigoPorTipo(req.tipo()); } while (codigoRepo.existsById(code));
            CodigoInvitacion c = new CodigoInvitacion();
            c.setCodigo(code);
            c.setTipo(req.tipo());
            c.setCreadoAt(LocalDateTime.now());
            codigoRepo.save(c);
            generados.add(Map.of(
                "codigo", code,
                "tipo", req.tipo().name(),
                "creadoAt", c.getCreadoAt().toString()
            ));
        }
        return ResponseEntity.ok(generados);
    }

    @GetMapping("/codigos")
    public List<Map<String, Object>> getCodigos() {
        return codigoRepo.findAllByOrderByCreadoAtDesc().stream()
            .map(c -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("codigo", c.getCodigo());
                m.put("tipo", c.getTipo() != null ? c.getTipo().name() : null);
                m.put("usado", c.isUsado());
                m.put("usadoPorUsername", c.getUsadoPorUsername());
                m.put("usadoAt", c.getUsadoAt() != null ? c.getUsadoAt().toString() : null);
                m.put("fechaVencimiento", c.getFechaVencimiento() != null ? c.getFechaVencimiento().toString() : null);
                m.put("creadoAt", c.getCreadoAt() != null ? c.getCreadoAt().toString() : null);
                return m;
            })
            .toList();
    }

    @GetMapping("/plan-precios")
    public List<PlanPrecio> getPlanPrecios() {
        return planPrecioRepo.findAll();
    }

    @PutMapping("/plan-precios/{tipo}")
    public ResponseEntity<?> updatePlanPrecio(
            @PathVariable TipoCodigo tipo,
            @RequestBody Map<String, BigDecimal> body) {
        PlanPrecio p = planPrecioRepo.findById(tipo)
            .orElseGet(() -> { PlanPrecio np = new PlanPrecio(); np.setTipo(tipo); return np; });
        if (body.containsKey("precioUsd")) p.setPrecioUsd(body.get("precioUsd"));
        if (body.containsKey("precioUyu")) p.setPrecioUyu(body.get("precioUyu"));
        if (body.containsKey("precioArs")) p.setPrecioArs(body.get("precioArs"));
        return ResponseEntity.ok(planPrecioRepo.save(p));
    }

    @DeleteMapping("/codigos/legacy")
    @Transactional
    public ResponseEntity<?> eliminarCodigosLegacy() {
        long eliminados = codigoRepo.deleteByTipoIsNull();
        return ResponseEntity.ok(Map.of("eliminados", eliminados));
    }

    @DeleteMapping("/tenants/{slug}")
    @Transactional
    public ResponseEntity<?> eliminarTenant(@PathVariable String slug) {
        if (DEMO_SLUG.equals(slug))
            return ResponseEntity.badRequest()
                .body(Map.of("error", "La barbería demo no se puede eliminar."));

        if (!tenantRepo.existsById(slug))
            return ResponseEntity.notFound().build();

        // Guardar username del admin antes de eliminar usuarios para limpiar su código
        String adminUsername = usuarioRepo.findByTenantIdAndActivoTrue(slug).stream()
            .filter(u -> "ADMIN".equals(u.getRol()))
            .map(u -> u.getUsername())
            .findFirst().orElse(null);

        // HorarioBarbero no tiene tenantId; se elimina via barberoIds
        List<Long> barberoIds = barberoRepo.findByTenantId(slug)
            .stream().map(Barbero::getId).toList();
        if (!barberoIds.isEmpty()) horarioRepo.deleteByBarberoIdIn(barberoIds);

        googleConexiones.desconectar(slug);

        // Resto en orden: hijos primero, tenant al final
        bloqueoRepo.deleteByTenantId(slug);
        turnoRepo.deleteByTenantId(slug);
        barberoRepo.deleteAll(barberoRepo.findByTenantId(slug));
        servicioRepo.deleteByTenantId(slug);
        categoriaServicioRepo.deleteByTenantId(slug);
        galeriaRepo.deleteByTenantId(slug);
        clienteNotaRepo.deleteByTenantId(slug);
        usuarioRepo.deleteByTenantId(slug);
        authCache.evictAll();
        negocioConfigRepo.deleteById(slug);
        tenantRepo.deleteById(slug);
        tenantConfigService.evictTenant(slug);
        tenantConfigService.evictNegocioConfig(slug);

        // Eliminar el código de invitación que usó este tenant
        if (adminUsername != null)
            codigoRepo.deleteAll(codigoRepo.findAllByUsadoPorUsername(adminUsername));

        cloudinaryService.deleteTenantFolder(slug);

        return ResponseEntity.ok(Map.of("eliminado", slug));
    }

    @PatchMapping("/tenants/{slug}/reset-password")
    public ResponseEntity<?> resetPassword(
            @PathVariable String slug,
            @RequestBody(required = false) Map<String, String> body) {
        var adminOpt = usuarioRepo.findByTenantIdAndActivoTrue(slug).stream()
            .filter(u -> "ADMIN".equals(u.getRol())).findFirst();
        if (adminOpt.isEmpty()) return ResponseEntity.notFound().build();
        var admin = adminOpt.get();
        String nuevaPass = body != null ? body.get("password") : null;
        if (nuevaPass == null || nuevaPass.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "password es obligatorio"));
        if (nuevaPass.length() < 8)
            return ResponseEntity.badRequest().body(Map.of("error", "La contraseña debe tener al menos 8 caracteres"));
        admin.setPassword(encoder.encode(nuevaPass));
        admin.setPasswordChangedAt(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC)
            .truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        usuarioRepo.save(admin);
        authCache.evict(admin.getUsername());
        // El login de la demo muestra estas credenciales precargadas: se mantienen al día con la contraseña nueva
        if (DEMO_SLUG.equals(slug)) demoCredenciales.actualizar(admin.getUsername(), nuevaPass);
        return ResponseEntity.ok(Map.of(
            "username", admin.getUsername(),
            "updated", true
        ));
    }

    record CodigoRenovacionRequest(String planTipo) {}

    @PostMapping("/tenants/{slug}/codigo-renovacion")
    public ResponseEntity<?> generarCodigoRenovacion(
            @PathVariable String slug,
            @RequestBody(required = false) CodigoRenovacionRequest req) {
        if (!tenantRepo.existsById(slug))
            return ResponseEntity.notFound().build();

        TipoCodigo tipo = (req != null && "PLAN_PROFESIONAL".equals(req.planTipo()))
            ? TipoCodigo.PLAN_PROFESIONAL : TipoCodigo.PLAN_EMPRENDEDOR;

        String codigo;
        do { codigo = generarCodigoPorTipo(tipo); } while (codigoRepo.existsById(codigo));

        CodigoInvitacion ci = new CodigoInvitacion();
        ci.setCodigo(codigo);
        ci.setTenantId(slug);
        ci.setTipo(tipo);
        ci.setUsado(false);
        ci.setCreadoAt(LocalDateTime.now());
        ci.setFechaVencimiento(java.time.LocalDate.now().plusDays(3));
        codigoRepo.save(ci);

        return ResponseEntity.ok(Map.of(
            "codigo", codigo,
            "tipo", tipo.name(),
            "vence", ci.getFechaVencimiento().toString()
        ));
    }

    @DeleteMapping("/codigos/{codigo}")
    @Transactional
    public ResponseEntity<?> eliminarCodigo(@PathVariable String codigo) {
        if (!codigoRepo.existsById(codigo))
            return ResponseEntity.notFound().build();
        codigoRepo.deleteById(codigo);
        return ResponseEntity.ok(Map.of("eliminado", codigo));
    }

    record ActualizarSuscripcionRequest(java.time.LocalDate fechaVencimiento, TipoCodigo tipoPlan, java.time.LocalDate fechaRegistro) {}

    @PatchMapping("/tenants/{slug}/suscripcion")
    public ResponseEntity<?> actualizarSuscripcion(
            @PathVariable String slug,
            @RequestBody ActualizarSuscripcionRequest req) {
        if (req.fechaVencimiento() == null || req.tipoPlan() == null)
            return ResponseEntity.badRequest().body(Map.of("error", "fechaVencimiento y tipoPlan son requeridos."));
        return tenantRepo.findById(slug)
            .map(existente -> {
                Tenant t = suscripcionService.fijar(slug, req.fechaVencimiento(), req.tipoPlan(), req.fechaRegistro());
                String adminUsername = usuarioRepo.findByTenantIdAndActivoTrue(slug).stream()
                    .filter(u -> "ADMIN".equals(u.getRol()))
                    .map(u -> u.getUsername())
                    .findFirst().orElse("—");
                return ResponseEntity.ok(new TenantResumen(
                    t.getId(), t.getNombre(), t.isActivo(), adminUsername,
                    t.getFechaRegistro(), t.getFechaVencimientoSuscripcion(),
                    t.getPlanTipo() != null ? t.getPlanTipo().name() : null
                ));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Gestión de barberos de la demo (solo superadmin) ──────────────────────

    @GetMapping("/tenants/barberia-demo/barberos")
    public List<Map<String, Object>> getDemoBarberos() {
        return barberoRepo.findByTenantId(DEMO_SLUG).stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("nombre", b.getNombre());
            m.put("especialidad", b.getEspecialidad());
            m.put("foto", b.getFoto());
            m.put("activo", b.getActivo());
            m.put("horarios", horarioRepo.findByBarberoId(b.getId()));
            return m;
        }).toList();
    }

    @PostMapping("/tenants/barberia-demo/barberos")
    @Transactional
    @CacheEvict(value = "barberos", key = "\"barberia-demo\"")
    public ResponseEntity<?> crearDemoBarbero(@RequestBody Map<String, Object> body) {
        String nombre = (String) body.get("nombre");
        if (nombre == null || nombre.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "nombre es obligatorio"));
        String password = (String) body.get("password");
        if (password == null || password.length() < 8)
            return ResponseEntity.badRequest().body(Map.of("error", "password obligatorio, mín. 8 caracteres"));
        Barbero b = new Barbero();
        b.setTenantId(DEMO_SLUG);
        b.setNombre(nombre.trim());
        b.setEspecialidad((String) body.get("especialidad"));
        if (body.containsKey("imagenUrl")) {
            String foto = (String) body.get("imagenUrl");
            b.setFoto(foto != null && !foto.isBlank() ? foto : null);
        }
        b.setActivo(true);
        barberoRepo.save(b);
        // Horario inicial desde configuración del negocio demo
        List<HorarioNegocio> negHorarios = horarioNegocioRepo.findByTenantId(DEMO_SLUG);
        if (negHorarios.isEmpty()) {
            for (int dia : new int[]{1, 2, 3, 4, 5, 6}) horarioRepo.save(h(b.getId(), dia, "09:00", "18:00"));
        } else {
            for (HorarioNegocio hn : negHorarios) {
                horarioRepo.save(h(b.getId(), hn.getDiaSemana(), hn.getHoraInicio(), hn.getHoraFin()));
            }
        }
        // Crear usuario vinculado al barbero demo
        String username = "barbero" + b.getId();
        Usuario u = new Usuario();
        u.setUsername(username);
        u.setPassword(encoder.encode(password));
        u.setTenantId(DEMO_SLUG);
        u.setRol("BARBERO");
        u.setBarberoId(b.getId());
        u.setActivo(true);
        usuarioRepo.save(u);
        // Guardar credenciales en plaintext para pre-cargar el login demo
        demoCredenciales.guardarBarbero(b.getId(), username, password);
        return ResponseEntity.ok(Map.of("id", b.getId(), "nombre", b.getNombre(), "username", username));
    }

    @PutMapping("/tenants/barberia-demo/barberos/{id}")
    @CacheEvict(value = "barberos", key = "\"barberia-demo\"")
    public ResponseEntity<?> actualizarDemoBarbero(@PathVariable Long id,
                                                     @RequestBody Map<String, Object> body) {
        return barberoRepo.findById(id)
            .filter(b -> DEMO_SLUG.equals(b.getTenantId()))
            .map(b -> {
                if (body.containsKey("nombre")) b.setNombre(((String) body.get("nombre")).trim());
                if (body.containsKey("especialidad")) b.setEspecialidad((String) body.get("especialidad"));
                if (body.containsKey("foto")) {
                    String oldFoto = b.getFoto();
                    String newFoto = (String) body.get("foto");
                    if (!java.util.Objects.equals(oldFoto, newFoto)) borrarArchivoLocal(oldFoto);
                    b.setFoto(newFoto);
                }
                if (body.containsKey("activo")) b.setActivo((Boolean) body.get("activo"));
                return ResponseEntity.ok(barberoRepo.save(b));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/tenants/barberia-demo/barberos/{id}")
    @Transactional
    @CacheEvict(value = "barberos", key = "\"barberia-demo\"")
    public ResponseEntity<?> eliminarDemoBarbero(@PathVariable Long id) {
        return barberoRepo.findById(id).filter(b -> DEMO_SLUG.equals(b.getTenantId())).map(b -> {
            String foto = b.getFoto();
            turnoRepo.deleteByBarberoId(id);
            bloqueoRepo.deleteByBarberoId(id);
            horarioRepo.deleteByBarberoIdIn(List.of(id));
            barberoRepo.deleteById(id);
            borrarArchivoLocal(foto);
            // Eliminar usuario vinculado (hard delete para demo)
            usuarioRepo.findFirstByBarberoIdAndActivoTrue(id)
                .ifPresent(u -> usuarioRepo.deleteById(u.getId()));
            // Limpiar credenciales demo
            demoCredenciales.eliminarBarbero(id);
            return ResponseEntity.ok(Map.of("eliminado", id));
        }).orElse(ResponseEntity.notFound().build());
    }

    private HorarioBarbero h(Long barberoId, int dia, String ini, String fin) {
        HorarioBarbero h = new HorarioBarbero();
        h.setBarberoId(barberoId);
        h.setDiaSemana(dia);
        h.setHoraInicio(ini);
        h.setHoraFin(fin);
        return h;
    }

    @PutMapping("/tenants/barberia-demo/barberos/{id}/horarios/{dia}")
    @Transactional
    public ResponseEntity<?> guardarHorarioDemoBarbero(
            @PathVariable Long id,
            @PathVariable int dia,
            @RequestBody Map<String, String> body) {
        if (barberoRepo.findById(id).filter(b -> DEMO_SLUG.equals(b.getTenantId())).isEmpty())
            return ResponseEntity.notFound().build();
        String inicio = body.get("horaInicio");
        String fin = body.get("horaFin");
        if (inicio == null || fin == null)
            return ResponseEntity.badRequest().body(Map.of("error", "horaInicio y horaFin son requeridos"));
        HorarioBarbero horario = horarioRepo.findByBarberoIdAndDiaSemana(id, dia)
            .orElseGet(() -> { HorarioBarbero nh = new HorarioBarbero(); nh.setBarberoId(id); nh.setDiaSemana(dia); return nh; });
        horario.setHoraInicio(inicio);
        horario.setHoraFin(fin);
        return ResponseEntity.ok(horarioRepo.save(horario));
    }

    @DeleteMapping("/tenants/barberia-demo/barberos/{id}/horarios/{dia}")
    @Transactional
    public ResponseEntity<?> eliminarHorarioDemoBarbero(
            @PathVariable Long id,
            @PathVariable int dia) {
        if (barberoRepo.findById(id).filter(b -> DEMO_SLUG.equals(b.getTenantId())).isEmpty())
            return ResponseEntity.notFound().build();
        horarioRepo.deleteByBarberoIdAndDiaSemana(id, dia);
        return ResponseEntity.ok(Map.of("eliminado", dia));
    }

    @PatchMapping("/tenants/barberia-demo/barberos/{id}/reset-password")
    public ResponseEntity<?> resetPasswordDemoBarbero(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        if (barberoRepo.findById(id).filter(b -> DEMO_SLUG.equals(b.getTenantId())).isEmpty())
            return ResponseEntity.notFound().build();
        var usuarioOpt = usuarioRepo.findFirstByBarberoIdAndActivoTrue(id);
        if (usuarioOpt.isEmpty())
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "El barbero no tiene usuario asociado"));
        var usuario = usuarioOpt.get();
        String nuevaPass = body != null ? body.get("password") : null;
        if (nuevaPass == null || nuevaPass.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "password es obligatorio"));
        if (nuevaPass.length() < 8)
            return ResponseEntity.badRequest().body(Map.of("error", "La contraseña debe tener al menos 8 caracteres"));
        usuario.setPassword(encoder.encode(nuevaPass));
        usuario.setPasswordChangedAt(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC)
            .truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        usuarioRepo.save(usuario);
        authCache.evict(usuario.getUsername());
        // Sincronizar contraseña en plaintext para el login demo
        demoCredenciales.actualizarBarbero(id, nuevaPass);
        return ResponseEntity.ok(Map.of("username", usuario.getUsername(), "updated", true));
    }

    @PostMapping("/tenants/barberia-demo/reset")
    @Transactional
    public ResponseEntity<?> resetDemo(
            @RequestHeader(value = "X-Demo-Reset-Token", required = false) String tokenHeader,
            Authentication auth) {
        boolean esSuperAdmin = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN"));
        boolean tieneToken = !demoResetToken.isBlank() && demoResetToken.equals(tokenHeader);
        if (!esSuperAdmin && !tieneToken)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "No autorizado"));
        demoResetService.resetear();
        return ResponseEntity.ok(Map.of("reset", true, "mensaje", "Demo reseteada correctamente."));
    }

    private String generarPasswordLegible() {
        // 4 letras mayúsculas + 4 dígitos + símbolo, mezcla aleatoria
        String letras = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        String digitos = "23456789";
        String simbolos = "@#$!";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(letras.charAt(RND.nextInt(letras.length())));
        for (int i = 0; i < 4; i++) sb.append(digitos.charAt(RND.nextInt(digitos.length())));
        sb.append(simbolos.charAt(RND.nextInt(simbolos.length())));
        // mezclar
        List<Character> chars = new ArrayList<>();
        for (char c : sb.toString().toCharArray()) chars.add(c);
        Collections.shuffle(chars, RND);
        StringBuilder result = new StringBuilder();
        for (char c : chars) result.append(c);
        return result.toString();
    }

    // ── Gestión de servicios de la demo ──────────────────────────────────────

    @GetMapping("/tenants/barberia-demo/servicios")
    public List<?> getDemoServicios() {
        return servicioRepo.findByTenantIdAndActivoTrue(DEMO_SLUG);
    }

    @PostMapping("/tenants/barberia-demo/servicios")
    public ResponseEntity<?> crearDemoServicio(@RequestBody Map<String, Object> body) {
        String nombre = (String) body.get("nombre");
        if (nombre == null || nombre.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "nombre es obligatorio"));
        com.agente.atencion.entity.Servicio s = new com.agente.atencion.entity.Servicio();
        s.setTenantId(DEMO_SLUG);
        s.setNombre(nombre.trim());
        s.setDescripcion((String) body.get("descripcion"));
        if (body.get("precio") != null)
            s.setPrecio(((Number) body.get("precio")).doubleValue());
        if (body.get("duracionMinutos") != null)
            s.setDuracionMinutos(((Number) body.get("duracionMinutos")).intValue());
        s.setEmoji((String) body.getOrDefault("emoji", "✂️"));
        s.setCategoria((String) body.get("categoria"));
        s.setImagenUrl((String) body.get("imagenUrl"));
        s.setImagenUrl2((String) body.get("imagenUrl2"));
        s.setImagenUrl3((String) body.get("imagenUrl3"));
        s.setActivo(true);
        return ResponseEntity.ok(servicioRepo.save(s));
    }

    @PutMapping("/tenants/barberia-demo/servicios/{id}")
    public ResponseEntity<?> actualizarDemoServicio(@PathVariable Long id,
                                                     @RequestBody Map<String, Object> body) {
        return servicioRepo.findById(id)
            .filter(s -> DEMO_SLUG.equals(s.getTenantId()))
            .map(s -> {
                if (body.containsKey("nombre"))         s.setNombre(((String) body.get("nombre")).trim());
                if (body.containsKey("descripcion"))    s.setDescripcion((String) body.get("descripcion"));
                if (body.containsKey("precio"))         s.setPrecio(((Number) body.get("precio")).doubleValue());
                if (body.containsKey("duracionMinutos")) s.setDuracionMinutos(((Number) body.get("duracionMinutos")).intValue());
                if (body.containsKey("emoji"))          s.setEmoji((String) body.get("emoji"));
                if (body.containsKey("categoria"))      s.setCategoria((String) body.get("categoria"));
                if (body.containsKey("imagenUrl"))      s.setImagenUrl((String) body.get("imagenUrl"));
                if (body.containsKey("imagenUrl2"))     s.setImagenUrl2((String) body.get("imagenUrl2"));
                if (body.containsKey("imagenUrl3"))     s.setImagenUrl3((String) body.get("imagenUrl3"));
                if (body.containsKey("activo"))         s.setActivo((Boolean) body.get("activo"));
                return ResponseEntity.ok(servicioRepo.save(s));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/tenants/barberia-demo/servicios/{id}")
    public ResponseEntity<?> eliminarDemoServicio(@PathVariable Long id) {
        return servicioRepo.findById(id)
            .filter(s -> DEMO_SLUG.equals(s.getTenantId()))
            .map(s -> {
                s.setActivo(false);
                servicioRepo.save(s);
                return ResponseEntity.ok(Map.of("eliminado", id));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Gestión de galería de la demo ─────────────────────────────────────────

    @GetMapping("/tenants/barberia-demo/galeria")
    public List<?> getDemoGaleria() {
        return galeriaRepo.findByTenantIdAndActivoTrue(DEMO_SLUG);
    }

    @PostMapping("/tenants/barberia-demo/galeria")
    public ResponseEntity<?> crearDemoGaleria(@RequestBody Map<String, Object> body) {
        String titulo = (String) body.get("titulo");
        String imagenUrl = (String) body.get("imagenUrl");
        if (titulo == null || titulo.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "titulo es obligatorio"));
        if (imagenUrl == null || imagenUrl.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "imagenUrl es obligatorio"));
        com.agente.atencion.entity.Galeria g = new com.agente.atencion.entity.Galeria();
        g.setTenantId(DEMO_SLUG);
        g.setTitulo(titulo.trim());
        g.setDescripcion((String) body.get("descripcion"));
        g.setImagenUrl(imagenUrl);
        g.setCategoria((String) body.get("categoria"));
        if (body.get("servicioId") != null)
            g.setServicioId(((Number) body.get("servicioId")).longValue());
        g.setActivo(true);
        return ResponseEntity.ok(galeriaRepo.save(g));
    }

    @PutMapping("/tenants/barberia-demo/galeria/{id}")
    public ResponseEntity<?> actualizarDemoGaleria(@PathVariable Long id,
                                                     @RequestBody Map<String, Object> body) {
        return galeriaRepo.findById(id)
            .filter(g -> DEMO_SLUG.equals(g.getTenantId()))
            .map(g -> {
                if (body.containsKey("titulo"))       g.setTitulo(((String) body.get("titulo")).trim());
                if (body.containsKey("descripcion"))  g.setDescripcion((String) body.get("descripcion"));
                if (body.containsKey("imagenUrl"))    g.setImagenUrl((String) body.get("imagenUrl"));
                if (body.containsKey("categoria"))    g.setCategoria((String) body.get("categoria"));
                if (body.containsKey("servicioId"))   g.setServicioId(((Number) body.get("servicioId")).longValue());
                if (body.containsKey("activo"))       g.setActivo((Boolean) body.get("activo"));
                return ResponseEntity.ok(galeriaRepo.save(g));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/tenants/barberia-demo/galeria/{id}")
    public ResponseEntity<?> eliminarDemoGaleria(@PathVariable Long id) {
        return galeriaRepo.findById(id)
            .filter(g -> DEMO_SLUG.equals(g.getTenantId()))
            .map(g -> {
                g.setActivo(false);
                galeriaRepo.save(g);
                return ResponseEntity.ok(Map.of("eliminado", id));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Gestión de categorías de la demo ──────────────────────────────────────

    @GetMapping("/tenants/barberia-demo/categorias")
    public List<?> getdemoCategorias() {
        return categoriaServicioRepo.findByTenantIdAndActivoTrueOrderByOrdenAsc(DEMO_SLUG);
    }

    @PostMapping("/tenants/barberia-demo/categorias")
    public ResponseEntity<?> crearDemoCategoria(@RequestBody Map<String, Object> body) {
        String nombre = (String) body.get("nombre");
        if (nombre == null || nombre.isBlank())
            return ResponseEntity.badRequest().body(Map.of("error", "nombre es obligatorio"));
        com.agente.atencion.entity.CategoriaServicio c = new com.agente.atencion.entity.CategoriaServicio();
        c.setTenantId(DEMO_SLUG);
        c.setNombre(nombre.trim());
        c.setEmoji((String) body.get("emoji"));
        if (body.get("orden") != null) c.setOrden(((Number) body.get("orden")).intValue());
        c.setActivo(true);
        return ResponseEntity.ok(categoriaServicioRepo.save(c));
    }

    @PutMapping("/tenants/barberia-demo/categorias/{id}")
    public ResponseEntity<?> actualizarDemoCategoria(@PathVariable Long id,
                                                      @RequestBody Map<String, Object> body) {
        return categoriaServicioRepo.findById(id)
            .filter(c -> DEMO_SLUG.equals(c.getTenantId()))
            .map(c -> {
                if (body.containsKey("nombre"))  c.setNombre(((String) body.get("nombre")).trim());
                if (body.containsKey("emoji"))   c.setEmoji((String) body.get("emoji"));
                if (body.containsKey("orden"))   c.setOrden(((Number) body.get("orden")).intValue());
                if (body.containsKey("activo"))  c.setActivo((Boolean) body.get("activo"));
                return ResponseEntity.ok(categoriaServicioRepo.save(c));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/tenants/barberia-demo/categorias/{id}")
    public ResponseEntity<?> eliminarDemoCategoria(@PathVariable Long id) {
        return categoriaServicioRepo.findById(id)
            .filter(c -> DEMO_SLUG.equals(c.getTenantId()))
            .map(c -> {
                c.setActivo(false);
                categoriaServicioRepo.save(c);
                return ResponseEntity.ok(Map.of("eliminado", id));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Configuración del negocio demo ───────────────────────────────────────

    @GetMapping("/tenants/barberia-demo/config")
    public ResponseEntity<?> getDemoConfig() {
        com.agente.atencion.entity.NegocioConfig cfg =
            negocioConfigRepo.findById(DEMO_SLUG)
                .orElseGet(() -> { var c = new com.agente.atencion.entity.NegocioConfig(); c.setTenantId(DEMO_SLUG); return c; });
        return ResponseEntity.ok(cfg);
    }

    @PutMapping("/tenants/barberia-demo/config")
    @Transactional
    public ResponseEntity<?> updateDemoConfig(@RequestBody Map<String, Object> body) {
        com.agente.atencion.entity.NegocioConfig cfg =
            negocioConfigRepo.findById(DEMO_SLUG)
                .orElseGet(() -> { var c = new com.agente.atencion.entity.NegocioConfig(); c.setTenantId(DEMO_SLUG); return c; });
        if (body.containsKey("nombre"))         cfg.setNombre((String) body.get("nombre"));
        if (body.containsKey("tagline"))        cfg.setTagline((String) body.get("tagline"));
        if (body.containsKey("heroTitulo1"))    cfg.setHeroTitulo1((String) body.get("heroTitulo1"));
        if (body.containsKey("heroTitulo2"))    cfg.setHeroTitulo2((String) body.get("heroTitulo2"));
        if (body.containsKey("heroDesc"))       cfg.setHeroDesc((String) body.get("heroDesc"));
        if (body.containsKey("footerDesc"))     cfg.setFooterDesc((String) body.get("footerDesc"));
        if (body.containsKey("direccion"))      cfg.setDireccion((String) body.get("direccion"));
        if (body.containsKey("telefono"))       cfg.setTelefono((String) body.get("telefono"));
        if (body.containsKey("email"))          cfg.setEmail((String) body.get("email"));
        if (body.containsKey("whatsapp"))       cfg.setWhatsapp((String) body.get("whatsapp"));
        if (body.containsKey("instagramHandle")) cfg.setInstagramHandle((String) body.get("instagramHandle"));
        if (body.containsKey("timeZone"))       cfg.setTimeZone((String) body.get("timeZone"));
        if (body.containsKey("colorPrimario"))  cfg.setColorPrimario((String) body.get("colorPrimario"));
        if (body.containsKey("colorFondo"))     cfg.setColorFondo((String) body.get("colorFondo"));
        if (body.containsKey("colorTexto"))     cfg.setColorTexto((String) body.get("colorTexto"));
        if (body.containsKey("logoUrl"))        cfg.setLogoUrl((String) body.get("logoUrl"));
        if (body.containsKey("heroBgUrl"))      cfg.setHeroBgUrl((String) body.get("heroBgUrl"));
        if (body.containsKey("moneda"))         cfg.setMoneda((String) body.get("moneda"));
        if (body.containsKey("paisCodigo"))     cfg.setPaisCodigo((String) body.get("paisCodigo"));
        if (body.containsKey("horario1"))       cfg.setHorario1((String) body.get("horario1"));
        if (body.containsKey("horario2"))       cfg.setHorario2((String) body.get("horario2"));
        if (body.containsKey("horario3"))       cfg.setHorario3((String) body.get("horario3"));
        com.agente.atencion.entity.NegocioConfig guardada = negocioConfigRepo.save(cfg);
        tenantClockService.invalidate(DEMO_SLUG);
        tenantConfigService.evictNegocioConfig(DEMO_SLUG);
        return ResponseEntity.ok(guardada);
    }

    private String generarCodigoPorTipo(TipoCodigo tipo) {
        StringBuilder sb = new StringBuilder(tipo.prefijo).append("-");
        for (int i = 0; i < LONGITUD_CODIGO; i++)
            sb.append(CHARS.charAt(RND.nextInt(CHARS.length())));
        return sb.toString();
    }
}
