package com.agente.atencion.service;

import com.agente.atencion.entity.ApiKey;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.repository.ApiKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiKeyServiceTest {

    private ApiKeyRepository claves;
    private TenantConfigService tenants;
    private ApiKeyService service;

    @BeforeEach
    void preparar() {
        claves = mock(ApiKeyRepository.class);
        tenants = mock(TenantConfigService.class);
        service = new ApiKeyService(claves, tenants);
        when(claves.save(any(ApiKey.class))).thenAnswer(i -> i.getArgument(0));
    }

    private Tenant tenant(String id, boolean activo, LocalDate vence) {
        Tenant t = new Tenant();
        t.setId(id);
        t.setActivo(activo);
        t.setFechaVencimientoSuscripcion(vence);
        when(tenants.getTenant(id)).thenReturn(t);
        return t;
    }

    private ApiKey guardada(String valor, boolean activa) {
        ApiKey k = new ApiKey();
        k.setId(1L);
        k.setTenantId("sur");
        k.setKeyHash(ApiKeyService.hash(valor));
        k.setActiva(activa);
        return k;
    }

    @Test
    void creaClaveConFormatoYGuardaSoloElHash() {
        tenant("sur", true, null);

        ApiKeyService.ClaveCreada creada = service.crear("sur", "  Mi sitio web ");

        assertThat(creada.valor()).startsWith("crt_live_").hasSizeGreaterThanOrEqualTo(50);
        ApiKey guardada = creada.clave();
        assertThat(guardada.getNombre()).isEqualTo("Mi sitio web");
        assertThat(guardada.getKeyHash()).hasSize(64).isEqualTo(ApiKeyService.hash(creada.valor()));
        assertThat(guardada.getKeyHash()).doesNotContain(creada.valor());
        assertThat(creada.valor()).startsWith(guardada.getPrefijo());
        assertThat(guardada.getPrefijo()).hasSize(ApiKeyService.LARGO_PREFIJO_VISIBLE);
        assertThat(guardada.isActiva()).isTrue();
    }

    @Test
    void dosClavesNuncaSeRepiten() {
        tenant("sur", true, null);

        String a = service.crear("sur", "a").valor();
        String b = service.crear("sur", "b").valor();

        assertThat(a).isNotEqualTo(b);
        assertThat(ApiKeyService.hash(a)).isNotEqualTo(ApiKeyService.hash(b));
    }

    @Test
    void rechazaNombresInvalidos() {
        tenant("sur", true, null);

        assertThatThrownBy(() -> service.crear("sur", "  ")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
        assertThatThrownBy(() -> service.crear("sur", null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.crear("sur", "x".repeat(61))).isInstanceOf(ResponseStatusException.class);
        verify(claves, never()).save(any());
    }

    @Test
    void demoDesactivadaVencidaOInexistenteNoPuedenCrear() {
        tenant(SuscripcionService.DEMO_SLUG, true, null);
        tenant("apagada", false, null);
        tenant("vencida", true, LocalDate.now().minusDays(30));
        when(tenants.getTenant("no-existe")).thenReturn(null);

        assertThatThrownBy(() -> service.crear(SuscripcionService.DEMO_SLUG, "x")).hasMessageContaining("403");
        assertThatThrownBy(() -> service.crear("apagada", "x")).hasMessageContaining("403");
        assertThatThrownBy(() -> service.crear("vencida", "x")).hasMessageContaining("403");
        assertThatThrownBy(() -> service.crear("no-existe", "x")).hasMessageContaining("404");
        verify(claves, never()).save(any());
    }

    @Test
    void noPermiteMasDeCincoClavesActivas() {
        tenant("sur", true, null);
        when(claves.countByTenantIdAndActivaTrue("sur")).thenReturn((long) ApiKeyService.MAXIMO_ACTIVAS);

        assertThatThrownBy(() -> service.crear("sur", "otra")).hasMessageContaining("409");
        verify(claves, never()).save(any());
    }

    @Test
    void validaUnaClaveActivaYRegistraElUso() {
        String valor = "crt_live_" + "A".repeat(43);
        ApiKey k = guardada(valor, true);
        when(claves.findByKeyHash(ApiKeyService.hash(valor))).thenReturn(Optional.of(k));

        Optional<ApiKey> resultado = service.validar(valor);

        assertThat(resultado).containsSame(k);
        assertThat(k.getUltimoUsoAt()).isNotNull();
        verify(claves).save(k);
    }

    @Test
    void noVuelveAEscribirElUsoDentroDeUnMinuto() {
        String valor = "crt_live_" + "B".repeat(43);
        ApiKey k = guardada(valor, true);
        k.setUltimoUsoAt(LocalDateTime.now().minusSeconds(10));
        when(claves.findByKeyHash(ApiKeyService.hash(valor))).thenReturn(Optional.of(k));

        assertThat(service.validar(valor)).isPresent();

        verify(claves, never()).save(any());
    }

    @Test
    void rechazaClavesAusentesMalFormadasRevocadasOInexistentes() {
        String revocada = "crt_live_" + "C".repeat(43);
        ApiKey k = guardada(revocada, true);
        k.setRevocadaAt(LocalDateTime.now());
        when(claves.findByKeyHash(ApiKeyService.hash(revocada))).thenReturn(Optional.of(k));
        String inactiva = "crt_live_" + "D".repeat(43);
        when(claves.findByKeyHash(ApiKeyService.hash(inactiva))).thenReturn(Optional.of(guardada(inactiva, false)));

        assertThat(service.validar(null)).isEmpty();
        assertThat(service.validar("")).isEmpty();
        assertThat(service.validar("sin-prefijo")).isEmpty();
        assertThat(service.validar("crt_live_" + "x".repeat(200))).isEmpty();
        assertThat(service.validar("crt_live_" + "Z".repeat(43))).isEmpty();
        assertThat(service.validar(revocada)).isEmpty();
        assertThat(service.validar(inactiva)).isEmpty();
    }

    @Test
    void revocarMarcaLaClaveYEsIdempotente() {
        ApiKey k = guardada("crt_live_" + "E".repeat(43), true);
        when(claves.findByIdAndTenantId(1L, "sur")).thenReturn(Optional.of(k));

        service.revocar("sur", 1L);
        service.revocar("sur", 1L);

        assertThat(k.isActiva()).isFalse();
        assertThat(k.getRevocadaAt()).isNotNull();
        ArgumentCaptor<ApiKey> captor = ArgumentCaptor.forClass(ApiKey.class);
        verify(claves).save(captor.capture());
    }

    @Test
    void noSePuedeRevocarUnaClaveDeOtraBarberia() {
        when(claves.findByIdAndTenantId(1L, "norte")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revocar("norte", 1L)).hasMessageContaining("404");
    }
}
