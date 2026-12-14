package com.agente.atencion.service;

import com.agente.atencion.entity.EstadoWebhook;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.WebhookEvento;
import com.agente.atencion.repository.WebhookEventoRepository;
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
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import static org.assertj.core.api.Assertions.assertThat;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(WebhookEventoServiceTest.Config.class)
class WebhookEventoServiceTest {

    @Autowired WebhookEventoService servicio;
    @Autowired WebhookEventoRepository eventos;

    private final AtomicInteger ejecuciones = new AtomicInteger();

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = WebhookEventoRepository.class)
    @Import(WebhookEventoService.class)
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:webhooks;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000", "sa", "");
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
    }

    @BeforeEach
    void limpiar() {
        eventos.deleteAll();
    }

    @Test
    void avisoYaProcesado_noSeEjecutaDeNuevoPeroCuentaElIntento() {
        avisar("ev-1", ejecuciones::incrementAndGet);
        avisar("ev-1", ejecuciones::incrementAndGet);

        assertThat(ejecuciones).hasValue(1);
        assertThat(unico().getEstado()).isEqualTo(EstadoWebhook.PROCESADO);
        assertThat(unico().getIntentos()).isEqualTo(2);
    }

    @Test
    void avisoQueFallo_quedaRegistradoYElReintentoLoProcesa() {
        assertThatThrownBy(() -> avisar("ev-1", () -> { throw new IllegalStateException("API caída"); }))
            .isInstanceOf(IllegalStateException.class);
        assertThat(unico().getEstado()).isEqualTo(EstadoWebhook.FALLIDO);
        assertThat(unico().getError()).isEqualTo("API caída");

        avisar("ev-1", ejecuciones::incrementAndGet);

        assertThat(ejecuciones).hasValue(1);
        assertThat(unico().getEstado()).isEqualTo(EstadoWebhook.PROCESADO);
        assertThat(unico().getError()).isNull();
    }

    @Test
    void dosAvisosIgualesALaVez_dejanUnSoloRegistroSinError() {
        var barrera = new CyclicBarrier(2);
        Runnable aviso = () -> {
            try {
                barrera.await();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            avisar("ev-1", ejecuciones::incrementAndGet);
        };

        CompletableFuture.allOf(CompletableFuture.runAsync(aviso), CompletableFuture.runAsync(aviso)).join();

        assertThat(unico().getIntentos()).isEqualTo(2);
        assertThat(unico().getEstado()).isEqualTo(EstadoWebhook.PROCESADO);
    }

    @Test
    void identificadorSinFirma_nuncaImpideProcesar() {
        servicio.registrarYProcesar(ProveedorPago.MERCADOPAGO, "77:555", "otro", "555", () -> {});
        servicio.registrarYProcesar(ProveedorPago.MERCADOPAGO, "77:555", "payment", "555", ejecuciones::incrementAndGet);

        assertThat(ejecuciones).hasValue(1);
        assertThat(unico().getIntentos()).isEqualTo(2);
    }

    @Test
    void sinIdentificador_seProcesaSinRegistrar() {
        avisar(null, ejecuciones::incrementAndGet);

        assertThat(ejecuciones).hasValue(1);
        assertThat(eventos.count()).isZero();
    }

    private void avisar(String eventId, Runnable accion) {
        servicio.procesar(ProveedorPago.PAYPAL, eventId, "PAYMENT.CAPTURE.COMPLETED", "CAP1", accion);
    }

    private WebhookEvento unico() {
        assertThat(eventos.count()).isEqualTo(1);
        return eventos.findAll().get(0);
    }
}
