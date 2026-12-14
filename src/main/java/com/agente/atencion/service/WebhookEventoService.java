package com.agente.atencion.service;

import com.agente.atencion.entity.EstadoWebhook;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.WebhookEvento;
import com.agente.atencion.repository.WebhookEventoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class WebhookEventoService {

    private static final Logger log = LoggerFactory.getLogger(WebhookEventoService.class);

    private final WebhookEventoRepository eventos;

    public WebhookEventoService(WebhookEventoRepository eventos) {
        this.eventos = eventos;
    }

    // Sin @Transactional a propósito: el registro de un fallo debe persistir aunque la acción revierta
    public void procesar(ProveedorPago proveedor, String eventId, String tipo, String recursoId, Runnable accion) {
        ejecutar(true, proveedor, eventId, tipo, recursoId, accion);
    }

    // Para identificadores que la firma no cubre: se anotan, pero nunca sirven para saltarse el procesamiento
    public void registrarYProcesar(ProveedorPago proveedor, String eventId, String tipo, String recursoId, Runnable accion) {
        ejecutar(false, proveedor, eventId, tipo, recursoId, accion);
    }

    private void ejecutar(boolean omitirRepetidos, ProveedorPago proveedor, String eventId, String tipo,
                          String recursoId, Runnable accion) {
        if (eventId == null || eventId.isBlank()) {
            accion.run();
            return;
        }
        WebhookEvento evento = registrar(proveedor, recortar(eventId, 150), recortar(tipo, 60), recortar(recursoId, 100));
        eventos.sumarIntento(evento.getId(), LocalDateTime.now());
        if (omitirRepetidos && evento.getEstado() == EstadoWebhook.PROCESADO) {
            log.info("Aviso repetido de {} ya procesado: {}", proveedor, evento.getEventId());
            return;
        }
        try {
            accion.run();
        } catch (RuntimeException e) {
            eventos.marcarFallido(evento.getId(), recortar(e.getMessage(), 500), LocalDateTime.now());
            throw e;
        }
        eventos.marcarProcesado(evento.getId(), LocalDateTime.now());
    }

    private WebhookEvento registrar(ProveedorPago proveedor, String eventId, String tipo, String recursoId) {
        return eventos.findByProveedorAndEventId(proveedor, eventId).orElseGet(() -> {
            WebhookEvento nuevo = new WebhookEvento();
            nuevo.setProveedor(proveedor);
            nuevo.setEventId(eventId);
            nuevo.setTipo(tipo);
            nuevo.setRecursoId(recursoId);
            nuevo.setEstado(EstadoWebhook.RECIBIDO);
            nuevo.setRecibidoAt(LocalDateTime.now());
            nuevo.setActualizadoAt(nuevo.getRecibidoAt());
            try {
                return eventos.saveAndFlush(nuevo);
            } catch (DataIntegrityViolationException e) {
                return eventos.findByProveedorAndEventId(proveedor, eventId).orElseThrow(() -> e);
            }
        });
    }

    private static String recortar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }
}
