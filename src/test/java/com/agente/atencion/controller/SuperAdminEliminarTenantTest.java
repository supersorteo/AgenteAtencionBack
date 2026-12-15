package com.agente.atencion.controller;

import com.agente.atencion.repository.*;
import com.agente.atencion.security.AuthCacheService;
import com.agente.atencion.service.CloudinaryService;
import com.agente.atencion.service.TenantConfigService;
import com.agente.atencion.service.google.GoogleConexionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuperAdminEliminarTenantTest {

    @Mock TenantRepository tenantRepo;
    @Mock UsuarioRepository usuarioRepo;
    @Mock CodigoInvitacionRepository codigoRepo;
    @Mock BarberoRepository barberoRepo;
    @Mock HorarioBarberoRepository horarioRepo;
    @Mock BloqueoHorarioRepository bloqueoRepo;
    @Mock TurnoRepository turnoRepo;
    @Mock ServicioRepository servicioRepo;
    @Mock CategoriaServicioRepository categoriaServicioRepo;
    @Mock GaleriaRepository galeriaRepo;
    @Mock NegocioConfigRepository negocioConfigRepo;
    @Mock ClienteNotaRepository clienteNotaRepo;
    @Mock CloudinaryService cloudinaryService;
    @Mock TenantConfigService tenantConfigService;
    @Mock AuthCacheService authCache;
    @Mock GoogleConexionService googleConexiones;
    @InjectMocks SuperAdminController controller;

    @BeforeEach
    void inyectarCampo() {
        ReflectionTestUtils.setField(controller, "googleConexiones", googleConexiones);
    }

    @Test
    void alEliminarUnaBarberiaSeRevocaSuConexionConGoogle() {
        when(tenantRepo.existsById("sur")).thenReturn(true);

        controller.eliminarTenant("sur");

        verify(googleConexiones).desconectar("sur");
    }

    @Test
    void laDemoNoSeEliminaNiSeDesconecta() {
        controller.eliminarTenant("barberia-demo");

        verifyNoInteractions(googleConexiones, tenantRepo);
    }
}
