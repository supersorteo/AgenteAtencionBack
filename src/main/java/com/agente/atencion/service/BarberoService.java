package com.agente.atencion.service;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.HorarioBarbero;
import com.agente.atencion.entity.HorarioNegocio;
import com.agente.atencion.repository.*;
import com.agente.atencion.security.AuthCacheService;
import com.agente.atencion.service.google.CalendarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class BarberoService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired private BarberoRepository barberoRepository;
    @Autowired private HorarioBarberoRepository horarioRepository;
    @Autowired private HorarioNegocioRepository horarioNegocioRepo;
    @Autowired private TurnoRepository turnoRepository;
    @Autowired private BloqueoHorarioRepository bloqueoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private AuthCacheService authCache;
    @Autowired private PlanLimitesService planLimites;
    @Autowired private CalendarioService calendarioService;

    @Transactional
    @CacheEvict(value = "barberos", key = "#tenantId")
    public Barbero crearConHorarios(String tenantId, Barbero barbero) {
        planLimites.validarNuevoBarbero(tenantId);
        barbero.setId(null);
        barbero.setTenantId(tenantId);
        Barbero saved = barberoRepository.save(barbero);
        List<HorarioNegocio> negocioHorarios = horarioNegocioRepo.findByTenantId(tenantId);
        if (negocioHorarios.isEmpty()) {
            // Fallback: Lun–Sáb 09:00–18:00 cuando el negocio aún no configuró sus horarios
            for (int dia = 1; dia <= 6; dia++) {
                HorarioBarbero h = new HorarioBarbero();
                h.setBarberoId(saved.getId());
                h.setDiaSemana(dia);
                h.setHoraInicio("09:00");
                h.setHoraFin("18:00");
                horarioRepository.save(h);
            }
        } else {
            for (HorarioNegocio hn : negocioHorarios) {
                HorarioBarbero h = new HorarioBarbero();
                h.setBarberoId(saved.getId());
                h.setDiaSemana(hn.getDiaSemana());
                h.setHoraInicio(hn.getHoraInicio());
                h.setHoraFin(hn.getHoraFin());
                horarioRepository.save(h);
            }
        }
        return saved;
    }

    @Transactional
    @CacheEvict(value = "barberos", key = "#tenantId")
    public void eliminarConCascade(String tenantId, Long id) {
        turnoRepository.findByBarberoId(id).forEach(turno -> calendarioService.anotarBorrado(turno.getId()));
        turnoRepository.deleteByBarberoId(id);
        bloqueoRepository.deleteByBarberoId(id);
        horarioRepository.deleteByBarberoId(id);
        usuarioRepository.findByBarberoId(id).ifPresent(u -> {
            usuarioRepository.delete(u);
            authCache.evict(u.getUsername());
        });
        barberoRepository.findById(id)
            .filter(b -> b.getTenantId().equals(tenantId))
            .ifPresent(barberoRepository::delete);
    }

    @Transactional
    public HorarioBarbero guardarHorarioDia(String tenantId, Long barberoId, HorarioBarbero horario) {
        List<HorarioNegocio> todosNegocio = horarioNegocioRepo.findByTenantId(tenantId);
        if (!todosNegocio.isEmpty()) {
            HorarioNegocio hn = todosNegocio.stream()
                .filter(n -> n.getDiaSemana().equals(horario.getDiaSemana()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El negocio está cerrado ese día"));
            LocalTime ini = LocalTime.parse(horario.getHoraInicio(), FMT);
            LocalTime fin = LocalTime.parse(horario.getHoraFin(), FMT);
            LocalTime negIni = LocalTime.parse(hn.getHoraInicio(), FMT);
            LocalTime negFin = LocalTime.parse(hn.getHoraFin(), FMT);
            if (ini.isBefore(negIni) || fin.isAfter(negFin))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El horario del barbero excede el horario del negocio (" +
                    hn.getHoraInicio() + "–" + hn.getHoraFin() + ")");
        }
        horario.setId(null);
        horario.setBarberoId(barberoId);
        horarioRepository.findByBarberoIdAndDiaSemana(barberoId, horario.getDiaSemana())
            .ifPresent(h -> horario.setId(h.getId()));
        return horarioRepository.save(horario);
    }

    @Transactional
    public void eliminarHorarioDia(Long barberoId, Integer dia) {
        horarioRepository.deleteByBarberoIdAndDiaSemana(barberoId, dia);
    }
}
