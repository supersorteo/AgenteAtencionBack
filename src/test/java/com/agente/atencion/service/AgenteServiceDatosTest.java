package com.agente.atencion.service;

import com.agente.atencion.entity.Barbero;
import com.agente.atencion.entity.HorarioBarbero;
import com.agente.atencion.entity.NegocioConfig;
import com.agente.atencion.repository.BarberoRepository;
import com.agente.atencion.repository.HorarioBarberoRepository;
import com.agente.atencion.repository.ServicioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgenteServiceDatosTest {

    @Mock BarberoRepository barberoRepository;
    @Mock HorarioBarberoRepository horarioRepository;
    @Mock ServicioRepository servicioRepository;
    @InjectMocks AgenteService servicio;

    @Test
    void incluyeContactoYRedesYOmiteLosVacios() {
        NegocioConfig cfg = config();
        cfg.setWhatsapp("59899111222");
        cfg.setInstagramHandle("corteo");
        cfg.setTelefono("");

        String datos = servicio.buildDatosNegocio(cfg, "mi-barberia");

        assertThat(datos).contains("WhatsApp: 59899111222", "Instagram: corteo")
            .doesNotContain("Teléfono:", "Dirección:", "=== BARBEROS", "=== SERVICIOS")
            .contains("recordatorio 24 horas antes");
    }

    @Test
    void laDemoNoPrometeCorreos() {
        String datos = servicio.buildDatosNegocio(config(), SuscripcionService.DEMO_SLUG);

        assertThat(datos).contains("no envía correos").doesNotContain("recordatorio 24 horas antes");
    }

    @Test
    void muestraLosDiasDeCadaBarberoOAvisaQueNoTiene() {
        when(barberoRepository.findByTenantIdAndActivoTrue("mi-barberia"))
            .thenReturn(List.of(barbero(1L, "Hugo"), barbero(2L, "Ana")));
        when(horarioRepository.findByBarberoIdIn(List.of(1L, 2L)))
            .thenReturn(List.of(dia(1L, 6), dia(1L, 2)));

        String datos = servicio.buildDatosNegocio(config(), "mi-barberia");

        assertThat(datos).contains("- Hugo. Atiende: martes 09:00-18:00, sábado 09:00-18:00")
            .contains("- Ana. Sin días de atención cargados");
    }

    private NegocioConfig config() {
        NegocioConfig cfg = new NegocioConfig();
        cfg.setNombre("Mi Barbería");
        return cfg;
    }

    private Barbero barbero(Long id, String nombre) {
        Barbero b = new Barbero();
        b.setId(id);
        b.setNombre(nombre);
        return b;
    }

    private HorarioBarbero dia(Long barberoId, int diaSemana) {
        HorarioBarbero h = new HorarioBarbero();
        h.setBarberoId(barberoId);
        h.setDiaSemana(diaSemana);
        h.setHoraInicio("09:00");
        h.setHoraFin("18:00");
        return h;
    }
}
