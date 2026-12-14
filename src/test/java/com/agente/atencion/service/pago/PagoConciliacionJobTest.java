package com.agente.atencion.service.pago;

import com.agente.atencion.config.MercadoPagoProperties;
import com.agente.atencion.config.PayPalProperties;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.CodigoInvitacionRepository;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.service.PagoConciliacionJob;
import com.agente.atencion.service.PagoService;
import com.agente.atencion.service.SuscripcionService;
import com.agente.atencion.service.TenantConfigService;
import com.agente.atencion.service.WebhookEventoService;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(PagoConciliacionJobTest.Config.class)
class PagoConciliacionJobTest {

    private static final BigDecimal MONTO = new BigDecimal("9990.00");

    @Autowired PagoConciliacionJob job;
    @Autowired PagoRepository pagos;
    @Autowired CodigoInvitacionRepository codigos;
    @Autowired MercadoPagoClient mercadoPago;
    @Autowired PayPalClient payPal;

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = PagoRepository.class)
    @Import({PagoService.class, com.agente.atencion.service.CorreoService.class, SuscripcionService.class, TenantConfigService.class, MercadoPagoService.class,
        PayPalService.class, MercadoPagoWebhookValidator.class, PagoConciliacionJob.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:conciliacion;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000", "sa", "");
        }
        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(dataSource);
            factory.setPackagesToScan("com.agente.atencion.entity");
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop"));
            return factory;
        }
        @Bean JpaTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }
        @Bean org.springframework.cache.CacheManager cacheManager() {
            return new org.springframework.cache.concurrent.ConcurrentMapCacheManager();
        }
        @Bean WebhookEventoService webhookEventoService() {
            return new WebhookEventoService(null);
        }
        @Bean MercadoPagoClient mercadoPagoClient() {
            return mock(MercadoPagoClient.class);
        }
        @Bean PayPalClient payPalClient() {
            return mock(PayPalClient.class);
        }
        @Bean MercadoPagoProperties mercadoPagoProperties() {
            return new MercadoPagoProperties(true, "https://mp.test", "TOKEN", "secreto", "u", "u", "u");
        }
        @Bean PayPalProperties payPalProperties() {
            return new PayPalProperties(true, "cid", "secret", "WH-1", "https://paypal.test", "u", "u");
        }
    }

    @BeforeEach
    void limpiar() {
        reset(mercadoPago, payPal);
        pagos.deleteAll();
        codigos.deleteAll();
    }

    @Test
    void avisoPerdido_seRecuperaYCorrerDosVecesNoDuplica() {
        Pago orden = crearOrden(ProveedorPago.MERCADOPAGO, 60);
        aprobadoEnMercadoPago(orden, 1L);

        job.conciliar();
        job.conciliar();

        assertThat(estado(orden)).isEqualTo(EstadoPago.APROBADO);
        assertThat(codigos.count()).isEqualTo(1);
    }

    @Test
    void siUnaConsultaFalla_sigueConLasDemas() {
        Pago sana = crearOrden(ProveedorPago.MERCADOPAGO, 60);
        Pago rota = crearOrden(ProveedorPago.MERCADOPAGO, 30);
        aprobadoEnMercadoPago(sana, 2L);
        when(mercadoPago.buscarPorReferencia(rota.getReferencia())).thenThrow(new IllegalStateException("API caída"));

        job.conciliar();

        assertThat(estado(rota)).isEqualTo(EstadoPago.PENDIENTE);
        assertThat(estado(sana)).isEqualTo(EstadoPago.APROBADO);
    }

    @Test
    void sinPagoAprobado_laOrdenSiguePendiente() {
        Pago orden = crearOrden(ProveedorPago.MERCADOPAGO, 60);
        when(mercadoPago.buscarPorReferencia(orden.getReferencia())).thenReturn(List.of(
            new MercadoPagoClient.PagoMp(3L, "rejected", orden.getReferencia(), MONTO, "ARS")));

        job.conciliar();

        assertThat(estado(orden)).isEqualTo(EstadoPago.PENDIENTE);
    }

    @Test
    void noConsultaOrdenesRecienCreadasNiDeMasDeTresDias() {
        crearOrden(ProveedorPago.MERCADOPAGO, 2);
        crearOrden(ProveedorPago.MERCADOPAGO, 60 * 24 * 4);

        job.conciliar();

        verify(mercadoPago, never()).buscarPorReferencia(anyString());
    }

    @Test
    void capturaDePayPalSinAviso_seRecupera() {
        Pago orden = crearOrden(ProveedorPago.PAYPAL, 60);
        var captura = new PayPalClient.Captura("CAP1", "COMPLETED",
            new PayPalClient.Monto("USD", MONTO), orden.getReferencia());
        when(payPal.obtenerOrden(orden.getExternalId())).thenReturn(new PayPalClient.OrdenPayPal(
            orden.getExternalId(), "COMPLETED", List.of(new PayPalClient.UnidadCompra(orden.getReferencia(),
                orden.getReferencia(), new PayPalClient.Pagos(List.of(captura)))), List.of()));

        job.conciliar();

        assertThat(estado(orden)).isEqualTo(EstadoPago.APROBADO);
    }

    private void aprobadoEnMercadoPago(Pago orden, long id) {
        when(mercadoPago.buscarPorReferencia(orden.getReferencia())).thenReturn(List.of(
            new MercadoPagoClient.PagoMp(id, "approved", orden.getReferencia(), MONTO, "ARS")));
    }

    private Pago crearOrden(ProveedorPago proveedor, int minutosAtras) {
        Pago pago = new Pago();
        pago.setReferencia(UUID.randomUUID().toString());
        pago.setProveedor(proveedor);
        pago.setExternalId(proveedor == ProveedorPago.PAYPAL ? "ORD12345" : null);
        pago.setTipoPlan(TipoCodigo.PLAN_EMPRENDEDOR);
        pago.setMonto(MONTO);
        pago.setMoneda(proveedor == ProveedorPago.PAYPAL ? "USD" : "ARS");
        pago.setEstado(EstadoPago.PENDIENTE);
        pago.setCreadoAt(LocalDateTime.now().minusMinutes(minutosAtras));
        return pagos.save(pago);
    }

    private EstadoPago estado(Pago orden) {
        return pagos.findByReferencia(orden.getReferencia()).orElseThrow().getEstado();
    }
}
