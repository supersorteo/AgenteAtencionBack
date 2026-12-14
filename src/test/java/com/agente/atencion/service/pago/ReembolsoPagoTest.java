package com.agente.atencion.service.pago;

import com.agente.atencion.config.MercadoPagoProperties;
import com.agente.atencion.config.PayPalProperties;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.CodigoInvitacionRepository;
import com.agente.atencion.repository.PagoRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(ReembolsoPagoTest.Config.class)
class ReembolsoPagoTest {

    private static final BigDecimal MONTO = new BigDecimal("9990.00");
    private static final PayPalService.FirmaWebhook FIRMA = new PayPalService.FirmaWebhook("t", "t", "s", "c", "a");

    @Autowired PagoService pagoService;
    @Autowired PayPalService payPalService;
    @Autowired MercadoPagoService mercadoPagoService;
    @Autowired PagoRepository pagos;
    @Autowired CodigoInvitacionRepository codigos;
    @Autowired com.agente.atencion.repository.WebhookEventoRepository eventos;
    @Autowired MercadoPagoClient mercadoPago;
    @Autowired PayPalClient payPal;

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = PagoRepository.class)
    @Import({PagoService.class, com.agente.atencion.service.CorreoService.class, SuscripcionService.class, TenantConfigService.class, MercadoPagoService.class,
        PayPalService.class, MercadoPagoWebhookValidator.class, WebhookEventoService.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:reembolsos;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000", "sa", "");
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
        eventos.deleteAll();
        when(payPal.verificarFirma(any(), any(), any(), any(), any(), any(), any())).thenReturn(true);
    }

    @Test
    void reembolsoConCodigoSinUsar_anulaElCodigo() {
        Pago orden = aprobada(ProveedorPago.MERCADOPAGO, "111");

        devueltoEnMercadoPago(orden, 111L, "refunded");

        assertThat(estado(orden)).isEqualTo(EstadoPago.REEMBOLSADO);
        assertThat(codigo(orden).isUsado()).isTrue();
        assertThat(codigo(orden).getUsadoPorUsername()).isEqualTo("reembolsado");
    }

    @Test
    void contracargoConCodigoYaUsado_noTocaAlNegocio() {
        Pago orden = aprobada(ProveedorPago.MERCADOPAGO, "111");
        var usado = codigo(orden);
        usado.setUsado(true);
        usado.setUsadoPorUsername("dueno");
        codigos.save(usado);

        devueltoEnMercadoPago(orden, 111L, "charged_back");

        assertThat(estado(orden)).isEqualTo(EstadoPago.REEMBOLSADO);
        assertThat(codigo(orden).getUsadoPorUsername()).isEqualTo("dueno");
    }

    @Test
    void reembolsoDeOtroPagoDeLaMismaOrden_noAnulaNada() {
        Pago orden = aprobada(ProveedorPago.MERCADOPAGO, "111");

        devueltoEnMercadoPago(orden, 222L, "refunded");

        assertThat(estado(orden)).isEqualTo(EstadoPago.APROBADO);
        assertThat(codigo(orden).isUsado()).isFalse();
    }

    @Test
    void paypalAprobadoSinVolverAlSitio_seCapturaUnaVez() {
        Pago orden = crear(ProveedorPago.PAYPAL, "ORD12345");
        when(payPal.obtenerOrden("ORD12345")).thenReturn(ordenPayPal(orden, "APPROVED", null));
        when(payPal.capturar("ORD12345")).thenReturn(ordenPayPal(orden, "COMPLETED", "COMPLETED"));

        payPalService.procesarWebhook(
            "{\"id\":\"WH-1\",\"event_type\":\"CHECKOUT.ORDER.APPROVED\",\"resource\":{\"id\":\"ORD12345\"}}", FIRMA);

        assertThat(estado(orden)).isEqualTo(EstadoPago.APROBADO);
        assertThat(codigos.count()).isEqualTo(1);
    }

    @Test
    void reembolsoParcialDePayPal_noAnulaYElTotalSi() {
        Pago orden = aprobada(ProveedorPago.PAYPAL, "ORD12345");
        when(payPal.obtenerOrden("ORD12345"))
            .thenReturn(ordenPayPal(orden, "COMPLETED", "PARTIALLY_REFUNDED"))
            .thenReturn(ordenPayPal(orden, "COMPLETED", "REFUNDED"));

        payPalService.procesarWebhook(devolucion("WH-2", "PAYMENT.CAPTURE.REFUNDED"), FIRMA);
        assertThat(estado(orden)).isEqualTo(EstadoPago.APROBADO);

        payPalService.procesarWebhook(devolucion("WH-3", "PAYMENT.CAPTURE.REFUNDED"), FIRMA);
        assertThat(estado(orden)).isEqualTo(EstadoPago.REEMBOLSADO);
    }

    @Test
    void reversionDePayPal_anulaElCodigo() {
        Pago orden = aprobada(ProveedorPago.PAYPAL, "ORD12345");

        payPalService.procesarWebhook(devolucion("WH-4", "PAYMENT.CAPTURE.REVERSED"), FIRMA);

        assertThat(estado(orden)).isEqualTo(EstadoPago.REEMBOLSADO);
        assertThat(codigo(orden).isUsado()).isTrue();
    }

    private static String devolucion(String id, String tipo) {
        return "{\"id\":\"" + id + "\",\"event_type\":\"" + tipo + "\",\"resource\":{\"id\":\"REF1\",\"links\":"
            + "[{\"rel\":\"up\",\"href\":\"https://api.paypal.com/v2/payments/captures/CAP1\"}]}}";
    }

    private PayPalClient.OrdenPayPal ordenPayPal(Pago orden, String estado, String estadoCaptura) {
        var pagosPayPal = estadoCaptura == null ? null : new PayPalClient.Pagos(List.of(new PayPalClient.Captura(
            "CAP1", estadoCaptura, new PayPalClient.Monto("USD", MONTO), orden.getReferencia())));
        return new PayPalClient.OrdenPayPal("ORD12345", estado, List.of(
            new PayPalClient.UnidadCompra(orden.getReferencia(), orden.getReferencia(), pagosPayPal)), List.of());
    }

    private void devueltoEnMercadoPago(Pago orden, long idPago, String estado) {
        when(mercadoPago.obtenerPago(String.valueOf(idPago))).thenReturn(
            new MercadoPagoClient.PagoMp(idPago, estado, orden.getReferencia(), MONTO, "ARS"));
        mercadoPagoService.verificarRetorno(orden.getReferencia(), String.valueOf(idPago));
    }

    private Pago aprobada(ProveedorPago proveedor, String externalId) {
        Pago orden = crear(proveedor, externalId);
        pagoService.confirmarAprobado(orden.getReferencia(), externalId, MONTO, orden.getMoneda(),
            "capture_id=CAP1 capture_status=COMPLETED");
        return pagos.findByReferencia(orden.getReferencia()).orElseThrow();
    }

    private Pago crear(ProveedorPago proveedor, String externalId) {
        Pago pago = new Pago();
        pago.setReferencia(UUID.randomUUID().toString());
        pago.setProveedor(proveedor);
        pago.setExternalId(proveedor == ProveedorPago.PAYPAL ? externalId : null);
        pago.setTipoPlan(TipoCodigo.PLAN_EMPRENDEDOR);
        pago.setMonto(MONTO);
        pago.setMoneda(proveedor == ProveedorPago.PAYPAL ? "USD" : "ARS");
        pago.setEstado(EstadoPago.PENDIENTE);
        pago.setCreadoAt(LocalDateTime.now());
        return pagos.save(pago);
    }

    private EstadoPago estado(Pago orden) {
        return pagos.findByReferencia(orden.getReferencia()).orElseThrow().getEstado();
    }

    private com.agente.atencion.entity.CodigoInvitacion codigo(Pago orden) {
        return codigos.findById(pagos.findByReferencia(orden.getReferencia()).orElseThrow().getCodigoGenerado()).orElseThrow();
    }
}
