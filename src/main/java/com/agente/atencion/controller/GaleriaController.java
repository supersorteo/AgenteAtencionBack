package com.agente.atencion.controller;

import com.agente.atencion.entity.Galeria;
import com.agente.atencion.repository.GaleriaRepository;
import com.agente.atencion.security.AuthUtils;
import com.agente.atencion.security.UsuarioAutenticado;
import com.agente.atencion.service.PlanLimitesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/galeria")
public class GaleriaController {

    private static final String DEMO_SLUG = "barberia-demo";

    @Autowired private GaleriaRepository galeriaRepository;
    @Autowired private PlanLimitesService planLimites;

    @GetMapping("/{tenantId}")
    public List<Galeria> listar(@PathVariable String tenantId) {
        return galeriaRepository.findByTenantIdAndActivoTrue(tenantId);
    }

    @PostMapping("/{tenantId}")
    public ResponseEntity<?> crear(@PathVariable String tenantId,
                                   @jakarta.validation.Valid @RequestBody Galeria galeria,
                                   Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        planLimites.validarNuevaFoto(tenantId);
        galeria.setId(null);
        galeria.setTenantId(tenantId);
        galeria.setActivo(true);
        return ResponseEntity.ok(galeriaRepository.save(galeria));
    }

    @PutMapping("/{tenantId}/{id}")
    public ResponseEntity<Galeria> actualizar(@PathVariable String tenantId,
                                               @PathVariable Long id,
                                               @jakarta.validation.Valid @RequestBody Galeria datos,
                                               Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return galeriaRepository.findById(id)
            .filter(g -> g.getTenantId().equals(tenantId))
            .map(g -> {
                g.setTitulo(datos.getTitulo());
                g.setDescripcion(datos.getDescripcion());
                g.setImagenUrl(datos.getImagenUrl());
                g.setCategoria(datos.getCategoria());
                g.setServicioId(datos.getServicioId());
                if (Boolean.TRUE.equals(datos.getActivo()) && !Boolean.TRUE.equals(g.getActivo())) {
                    planLimites.validarNuevaFoto(tenantId);
                }
                g.setActivo(datos.getActivo());
                return ResponseEntity.ok(galeriaRepository.save(g));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{tenantId}/{id}")
    public ResponseEntity<Void> ocultar(@PathVariable String tenantId,
                                         @PathVariable Long id,
                                         Authentication auth) {
        if (!AuthUtils.isAdmin(auth, tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        if (DEMO_SLUG.equals(tenantId)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return galeriaRepository.findById(id)
            .filter(g -> g.getTenantId().equals(tenantId))
            .map(g -> {
                g.setActivo(false);
                galeriaRepository.save(g);
                return ResponseEntity.ok().<Void>build();
            })
            .orElse(ResponseEntity.notFound().build());
    }
}
