package com.agente.atencion.service;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.Servicio;
import com.agente.atencion.entity.Turno;
import com.agente.atencion.repository.*;
import com.agente.atencion.security.AuthCacheService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class DemoResetService {

    private static final String TENANT_ID = "barberia-demo";
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final TurnoRepository turnoRepo;
    private final BloqueoHorarioRepository bloqueoRepo;
    private final UsuarioRepository usuarioRepo;
    private final BarberoRepository barberoRepo;
    private final ServicioRepository servicioRepo;
    private final DemoCredencialService demoCredenciales;
    private final TenantConfigService tenantConfigService;
    private final AuthCacheService authCache;
    private final PasswordEncoder encoder;

    public DemoResetService(TurnoRepository turnoRepo, BloqueoHorarioRepository bloqueoRepo,
                            UsuarioRepository usuarioRepo, BarberoRepository barberoRepo,
                            ServicioRepository servicioRepo,
                            DemoCredencialService demoCredenciales,
                            TenantConfigService tenantConfigService, AuthCacheService authCache,
                            PasswordEncoder encoder) {
        this.turnoRepo = turnoRepo;
        this.bloqueoRepo = bloqueoRepo;
        this.usuarioRepo = usuarioRepo;
        this.barberoRepo = barberoRepo;
        this.servicioRepo = servicioRepo;
        this.demoCredenciales = demoCredenciales;
        this.tenantConfigService = tenantConfigService;
        this.authCache = authCache;
        this.encoder = encoder;
    }

    @Scheduled(cron = "0 0 6 * * *", zone = "UTC")
    @Transactional
    public void resetear() {
        // Solo afecta al tenant demo — barberos, servicios y galería se conservan
        turnoRepo.deleteByTenantId(TENANT_ID);
        bloqueoRepo.deleteByTenantId(TENANT_ID);

        // Resetear contraseña admin → admin123
        usuarioRepo.findByTenantIdAndActivoTrue(TENANT_ID).stream()
            .filter(u -> "ADMIN".equals(u.getRol()))
            .findFirst()
            .ifPresent(admin -> {
                admin.setPassword(encoder.encode("admin123"));
                admin.setPasswordChangedAt(LocalDateTime.now(ZoneOffset.UTC)
                    .truncatedTo(ChronoUnit.SECONDS));
                usuarioRepo.save(admin);
                authCache.evict(admin.getUsername());
                demoCredenciales.actualizar(admin.getUsername(), "admin123");
            });

        tenantConfigService.evictTenant(TENANT_ID);
        tenantConfigService.evictNegocioConfig(TENANT_ID);

        crearTurnosDemoEjemplo();
    }

    private void crearTurnosDemoEjemplo() {
        List<Barbero> barberos = barberoRepo.findByTenantIdAndActivoTrue(TENANT_ID);
        List<Servicio> servicios = servicioRepo.findByTenantIdAndActivoTrue(TENANT_ID);
        if (barberos.isEmpty() || servicios.isEmpty()) return;

        // Nombres ficticios para los turnos de ejemplo
        String[] clientes = {
            "Carlos M.", "Ana L.", "Roberto F.", "Valentina R.",
            "Diego S.", "Lucía P.", "Martín G.", "Sofía B."
        };
        // Horas realistas distribuidas en la jornada
        String[] horas = { "09:00", "09:30", "10:00", "11:00", "14:00", "15:30", "16:00", "17:00" };

        LocalDate hoy = LocalDate.now();
        int clienteIdx = 0;

        // 2-3 turnos por cada uno de los próximos 3 días hábiles (lun-sab)
        int diasAgendados = 0;
        LocalDate cursor = hoy;
        while (diasAgendados < 3) {
            cursor = cursor.plusDays(1);
            if (cursor.getDayOfWeek() == DayOfWeek.SUNDAY) continue;

            int turnosPorDia = diasAgendados == 0 ? 3 : 2;
            for (int t = 0; t < turnosPorDia && clienteIdx < clientes.length; t++, clienteIdx++) {
                Barbero barbero = barberos.get(clienteIdx % barberos.size());
                Servicio servicio = servicios.get(clienteIdx % servicios.size());

                String hora = horas[(clienteIdx * 3) % horas.length];
                int duracion = servicio.getDuracionMinutos() != null ? servicio.getDuracionMinutos() : 30;
                String horaFin = LocalTime.parse(hora, FMT).plusMinutes(duracion).format(FMT);

                Turno turno = new Turno();
                turno.setTenantId(TENANT_ID);
                turno.setPaciente(clientes[clienteIdx]);
                turno.setTelefono("+598 9" + (1000000 + clienteIdx * 123456));
                turno.setServicio(servicio.getNombre());
                turno.setBarberoId(barbero.getId());
                turno.setFecha(cursor);
                turno.setHora(hora);
                turno.setHoraFin(horaFin);
                turno.setEstado("RESERVADO");
                turnoRepo.save(turno);
            }
            diasAgendados++;
        }
    }
}
