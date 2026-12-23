package com.agente.atencion.controller;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.HorarioBarbero;
import com.agente.atencion.repository.*;
import com.agente.atencion.security.AuthUtils;
import com.agente.atencion.security.UsuarioAutenticado;
import com.agente.atencion.service.BarberoService;
import com.agente.atencion.service.DisponibilidadCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/barberos")
public class BarberoController {

    private static final Logger log = LoggerFactory.getLogger(BarberoController.class);
    private static final String DEMO_SLUG = "barberia-demo";
    @Autowired private BarberoRepository barberoRepository;
    @Autowired private HorarioBarberoRepository horarioRepository;
    @Autowired private TurnoRepository turnoRepository;
    @Autowired private BloqueoHorarioRepository bloqueoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private BarberoService barberoService;
    @Autowired private DisponibilidadCache disponibilidadCache;
    @Autowired private com.agente.atencion.service.PlanLimitesService planLimites;

    @GetMapping("/{tenantId}")
    public List<Barbero> listar(@PathVariable String tenantId) {
        return barberoRepository.findByTenantIdAndActivoTrue(tenantId);
    }

    @PostMapping("/{tenantId}")
    public ResponseEntity<Barbero> crear(@PathVariable String tenantId, @jakarta.validation.Valid @RequestBody Barbero barbero,
                                          Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) {
            log.warn("FORBIDDEN crear-barbero tenant={}", tenantId);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (DEMO_SLUG.equals(tenantId))
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        Barbero saved = barberoService.crearConHorarios(tenantId, barbero);
        disponibilidadCache.evictTenant(tenantId);
        log.info("barbero-creado tenant={} id={} nombre={}", tenantId, saved.getId(), saved.getNombre());
        return ResponseEntity.ok(saved);
    }

    @PutMapping("/{tenantId}/{id}")
    @CacheEvict(value = "barberos", key = "#tenantId")
    public ResponseEntity<Barbero> actualizar(@PathVariable String tenantId,
                                               @PathVariable Long id,
                                               @jakarta.validation.Valid @RequestBody Barbero datos,
                                               Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return barberoRepository.findById(id)
            .filter(b -> b.getTenantId().equals(tenantId))
            .map(b -> {
                b.setNombre(datos.getNombre());
                b.setEspecialidad(datos.getEspecialidad());
                b.setFoto(datos.getFoto());
                if (Boolean.TRUE.equals(datos.getActivo()) && !Boolean.TRUE.equals(b.getActivo())) {
                    planLimites.validarNuevoBarbero(tenantId);
                }
                b.setActivo(datos.getActivo());
                Barbero guardado = barberoRepository.save(b);
                disponibilidadCache.evictTenant(tenantId);
                return ResponseEntity.ok(guardado);
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{tenantId}/{id}/impacto")
    public ResponseEntity<Map<String, Object>> impacto(@PathVariable String tenantId,
                                                        @PathVariable Long id,
                                                        Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return barberoRepository.findById(id)
            .filter(b -> b.getTenantId().equals(tenantId))
            .map(b -> {
                long turnos = turnoRepository.countByBarberoId(id);
                boolean tieneUsuario = usuarioRepository.findByBarberoId(id).isPresent();
                return ResponseEntity.ok(Map.<String, Object>of(
                    "nombre", b.getNombre(),
                    "turnos", turnos,
                    "tieneUsuario", tieneUsuario
                ));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{tenantId}/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String tenantId, @PathVariable Long id,
                                          Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) {
            log.warn("FORBIDDEN eliminar-barbero tenant={} id={}", tenantId, id);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (barberoRepository.findById(id).filter(b -> b.getTenantId().equals(tenantId)).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        log.info("barbero-eliminado tenant={} id={}", tenantId, id);
        barberoService.eliminarConCascade(tenantId, id);
        disponibilidadCache.evictTenant(tenantId);
        return ResponseEntity.ok().build();
    }

    record EmailRequest(@jakarta.validation.constraints.Email @jakarta.validation.constraints.Size(max = 120) String email) {}

    @GetMapping("/{tenantId}/{id}/email")
    public ResponseEntity<Map<String, String>> emailDeBarbero(@PathVariable String tenantId, @PathVariable Long id,
                                                              Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return leerEmail(tenantId, id);
    }

    @PutMapping("/{tenantId}/{id}/email")
    public ResponseEntity<Void> guardarEmailDeBarbero(@PathVariable String tenantId, @PathVariable Long id,
                                                      @jakarta.validation.Valid @RequestBody EmailRequest request,
                                                      Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId) || DEMO_SLUG.equals(tenantId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return guardarEmail(tenantId, id, request);
    }

    // Cada barbero administra su propio email de avisos
    @GetMapping("/{tenantId}/mi-email")
    public ResponseEntity<Map<String, String>> miEmail(@PathVariable String tenantId, Authentication auth) {
        UsuarioAutenticado u = barberoAutenticado(auth, tenantId);
        if (u == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return leerEmail(tenantId, u.barberoId());
    }

    @PutMapping("/{tenantId}/mi-email")
    public ResponseEntity<Void> guardarMiEmail(@PathVariable String tenantId,
                                               @jakarta.validation.Valid @RequestBody EmailRequest request,
                                               Authentication auth) {
        UsuarioAutenticado u = barberoAutenticado(auth, tenantId);
        if (u == null || DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return guardarEmail(tenantId, u.barberoId(), request);
    }

    private UsuarioAutenticado barberoAutenticado(Authentication auth, String tenantId) {
        if (auth == null || !(auth.getPrincipal() instanceof UsuarioAutenticado u)) return null;
        return u.barberoId() != null && tenantId.equals(u.tenantId()) ? u : null;
    }

    private ResponseEntity<Map<String, String>> leerEmail(String tenantId, Long barberoId) {
        return barberoRepository.findById(barberoId)
            .filter(b -> b.getTenantId().equals(tenantId))
            .map(b -> ResponseEntity.ok(Map.of("email", b.getEmail() == null ? "" : b.getEmail())))
            .orElse(ResponseEntity.notFound().build());
    }

    private ResponseEntity<Void> guardarEmail(String tenantId, Long barberoId, EmailRequest request) {
        return barberoRepository.findById(barberoId)
            .filter(b -> b.getTenantId().equals(tenantId))
            .map(b -> {
                String email = request.email() == null ? "" : request.email().trim();
                b.setEmail(email.isEmpty() ? null : email);
                barberoRepository.save(b);
                return ResponseEntity.noContent().<Void>build();
            })
            .orElseGet(() -> ResponseEntity.notFound().<Void>build());
    }

    // Barbero actualiza su propio perfil (solo foto y especialidad)
    @PatchMapping("/{tenantId}/mi-perfil")
    @CacheEvict(value = "barberos", key = "#tenantId")
    public ResponseEntity<Barbero> actualizarMiPerfil(@PathVariable String tenantId,
                                                       @jakarta.validation.Valid @RequestBody Barbero datos,
                                                       Authentication auth) {
        if (!(auth.getPrincipal() instanceof UsuarioAutenticado u) || u.barberoId() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!tenantId.equals(u.tenantId())) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return barberoRepository.findById(u.barberoId())
            .filter(b -> b.getTenantId().equals(tenantId))
            .map(b -> {
                if (datos.getEspecialidad() != null) b.setEspecialidad(datos.getEspecialidad());
                if (datos.getFoto() != null) b.setFoto(datos.getFoto());
                return ResponseEntity.ok(barberoRepository.save(b));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    // Horario semanal del barbero
    @GetMapping("/{tenantId}/{id}/horario")
    public ResponseEntity<List<HorarioBarbero>> getHorario(@PathVariable String tenantId, @PathVariable Long id) {
        if (barberoRepository.findById(id).filter(b -> tenantId.equals(b.getTenantId())).isEmpty())
            return ResponseEntity.notFound().build();
        return ResponseEntity.ok(horarioRepository.findByBarberoId(id));
    }

    @PostMapping("/{tenantId}/{id}/horario")
    public ResponseEntity<HorarioBarbero> setHorarioDia(@PathVariable String tenantId,
                                                          @PathVariable Long id,
                                                          @jakarta.validation.Valid @RequestBody HorarioBarbero horario,
                                                          Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (barberoRepository.findById(id).filter(b -> b.getTenantId().equals(tenantId)).isEmpty())
            return ResponseEntity.notFound().build();
        HorarioBarbero guardado = barberoService.guardarHorarioDia(tenantId, id, horario);
        disponibilidadCache.evictTenant(tenantId);
        return ResponseEntity.ok(guardado);
    }

    @DeleteMapping("/{tenantId}/{id}/horario/{dia}")
    public ResponseEntity<Void> eliminarDia(@PathVariable String tenantId,
                                             @PathVariable Long id,
                                             @PathVariable Integer dia,
                                             Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (barberoRepository.findById(id).filter(b -> b.getTenantId().equals(tenantId)).isEmpty())
            return ResponseEntity.notFound().build();
        barberoService.eliminarHorarioDia(id, dia);
        disponibilidadCache.evictTenant(tenantId);
        return ResponseEntity.ok().build();
    }
}
