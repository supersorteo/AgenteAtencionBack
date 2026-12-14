package com.agente.atencion.service;

import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.service.pago.MercadoPagoService;
import com.agente.atencion.service.pago.PayPalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class PagoConciliacionJob {

    private static final Logger log = LoggerFactory.getLogger(PagoConciliacionJob.class);
    static final int MINUTOS_DE_ESPERA = 10;
    static final int DIAS_DE_BUSQUEDA = 3;

    private final PagoRepository pagos;
    private final MercadoPagoService mercadoPago;
    private final PayPalService payPal;

    public PagoConciliacionJob(PagoRepository pagos, MercadoPagoService mercadoPago, PayPalService payPal) {
        this.pagos = pagos;
        this.mercadoPago = mercadoPago;
        this.payPal = payPal;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    public void conciliar() {
        LocalDateTime ahora = LocalDateTime.now();
        for (Pago orden : pagos.findTop50ByEstadoAndCreadoAtBetweenOrderByCreadoAtDesc(
                EstadoPago.PENDIENTE, ahora.minusDays(DIAS_DE_BUSQUEDA), ahora.minusMinutes(MINUTOS_DE_ESPERA))) {
            try {
                if (orden.getProveedor() == ProveedorPago.PAYPAL) payPal.conciliar(orden);
                else mercadoPago.conciliar(orden);
            } catch (RuntimeException e) {
                log.warn("[PagoConciliacionJob] no se pudo conciliar la orden {}: {}", orden.getReferencia(), e.getMessage());
            }
        }
    }
}
