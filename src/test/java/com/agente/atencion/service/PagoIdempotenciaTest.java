package com.agente.atencion.service;

import com.agente.atencion.entity.EstadoCorreo;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.CodigoInvitacionRepository;
import com.agente.atencion.repository.CorreoRepository;
import com.agente.atencion.repository.PagoRepository;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(PagoIdempotenciaTest.Config.class)
class PagoIdempotenciaTest {

    private static final BigDecimal MONTO = new BigDecimal("9990.00");

    @Autowired PagoService pagoService;
    @Autowired PagoRepository pagos;
    @Autowired CodigoInvitacionRepository codigos;
    @Autowired EntityManagerFactory fabrica;
    @Autowired CorreoRepository correos;
    @Autowired PlatformTransactionManager transacciones;

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = PagoRepository.class)
    @Import({PagoService.class, CorreoService.class, SuscripcionService.class, TenantConfigService.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:pagos;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000", "sa", "");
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
    }

    @BeforeEach
    void limpiar() {
        pagos.deleteAll();
        codigos.deleteAll();
        correos.deleteAll();
    }

    @AfterEach
    void cerrarPeticion() {
        var abierta = (EntityManagerHolder) TransactionSynchronizationManager.unbindResourceIfPossible(fabrica);
        if (abierta != null) abierta.getEntityManager().close();
    }

    @Test
    void avisoRepetidoConCopiaViejaNoGeneraOtroCodigo() {
        String referencia = leerOrdenComoPeticionA();
        enOtraPeticion(() -> confirmar(referencia));

        confirmar(referencia);

        assertThat(codigos.count()).isEqualTo(1);
    }

    @Test
    void rechazoConCopiaViejaNoPisaUnPagoYaAprobado() {
        String referencia = leerOrdenComoPeticionA();
        enOtraPeticion(() -> confirmar(referencia));

        pagoService.marcarRechazado(referencia, "555000999", "prueba");

        cerrarPeticion();
        assertThat(pagoService.obtenerPorReferencia(referencia).getEstado()).isEqualTo(EstadoPago.APROBADO);
    }

    @Test
    void avisoRepetidoEncolaUnSoloCorreo() {
        String referencia = crearOrdenPendiente();

        confirmar(referencia);
        confirmar(referencia);

        assertThat(correos.findAll()).singleElement().satisfies(correo -> {
            assertThat(correo.getDestinatario()).isEqualTo("cliente@correo.com");
            assertThat(correo.getReferencia()).isEqualTo(referencia);
            assertThat(correo.getEstado()).isEqualTo(EstadoCorreo.PENDIENTE);
            assertThat(correo.getIntentos()).isZero();
        });
    }

    @Test
    void montoDistintoNoEncolaCorreo() {
        String referencia = crearOrdenPendiente();

        pagoService.confirmarAprobado(referencia, "555000111", BigDecimal.ONE, "ARS", "prueba");

        assertThat(correos.count()).isZero();
    }

    @Test
    void siLaConfirmacionSeRevierteNoQuedaCorreo() {
        String referencia = crearOrdenPendiente();

        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            confirmar(referencia);
            estado.setRollbackOnly();
        });

        assertThat(correos.count()).isZero();
        assertThat(codigos.count()).isZero();
    }

    // Igual que open-in-view: toda la "petición A" comparte un mismo EntityManager
    private String leerOrdenComoPeticionA() {
        String referencia = crearOrdenPendiente();
        TransactionSynchronizationManager.bindResource(fabrica,
            new EntityManagerHolder(fabrica.createEntityManager()));
        assertThat(pagoService.obtenerPorReferencia(referencia).getEstado()).isEqualTo(EstadoPago.PENDIENTE);
        return referencia;
    }

    private void enOtraPeticion(Runnable accion) {
        CompletableFuture.runAsync(accion).join();
    }

    private String crearOrdenPendiente() {
        Pago pago = new Pago();
        pago.setReferencia(UUID.randomUUID().toString());
        pago.setProveedor(ProveedorPago.MERCADOPAGO);
        pago.setTipoPlan(TipoCodigo.PLAN_EMPRENDEDOR);
        pago.setMonto(MONTO);
        pago.setMoneda("ARS");
        pago.setEmail("cliente@correo.com");
        pago.setEstado(EstadoPago.PENDIENTE);
        pago.setCreadoAt(LocalDateTime.now());
        return pagos.save(pago).getReferencia();
    }

    private void confirmar(String referencia) {
        pagoService.confirmarAprobado(referencia, "555000111", MONTO, "ARS", "prueba");
    }
}
