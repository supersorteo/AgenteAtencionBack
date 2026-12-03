package com.agente.atencion.service;

import com.agente.atencion.entity.DemoCredencial;
import com.agente.atencion.repository.DemoCredencialRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class DemoCredencialService {

    private final DemoCredencialRepository repo;

    public DemoCredencialService(DemoCredencialRepository repo) {
        this.repo = repo;
    }

    public Optional<DemoCredencial> obtener() {
        return repo.findById(SuscripcionService.DEMO_SLUG);
    }

    public Optional<DemoCredencial> obtenerBarbero() {
        return repo.findById(SuscripcionService.DEMO_SLUG + "-barbero");
    }

    // Solo se llama al reiniciar la contraseña del administrador de la demo desde el superadmin
    public void actualizar(String username, String password) {
        DemoCredencial c = repo.findById(SuscripcionService.DEMO_SLUG).orElseGet(() -> {
            DemoCredencial nueva = new DemoCredencial();
            nueva.setTenantId(SuscripcionService.DEMO_SLUG);
            return nueva;
        });
        c.setUsername(username);
        c.setPassword(password);
        repo.save(c);
    }

    // ── Credenciales por barbero (una fila por barbero, clave: DEMO_SLUG-barbero-{id}) ──

    public void guardarBarbero(Long barberoId, String username, String password) {
        String key = SuscripcionService.DEMO_SLUG + "-barbero-" + barberoId;
        DemoCredencial c = repo.findById(key).orElseGet(() -> {
            DemoCredencial n = new DemoCredencial();
            n.setTenantId(key);
            return n;
        });
        c.setUsername(username);
        c.setPassword(password);
        repo.save(c);
    }

    public void actualizarBarbero(Long barberoId, String password) {
        String key = SuscripcionService.DEMO_SLUG + "-barbero-" + barberoId;
        repo.findById(key).ifPresent(c -> { c.setPassword(password); repo.save(c); });
    }

    public void eliminarBarbero(Long barberoId) {
        repo.deleteById(SuscripcionService.DEMO_SLUG + "-barbero-" + barberoId);
    }

    public Optional<DemoCredencial> obtenerPorBarberoId(Long barberoId) {
        return repo.findById(SuscripcionService.DEMO_SLUG + "-barbero-" + barberoId);
    }
}
