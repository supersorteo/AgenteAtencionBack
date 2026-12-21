package com.agente.atencion.service;

import com.agente.atencion.entity.CodigoInvitacion;
import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.PlanPrecio;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.Tenant;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.entity.TipoCorreo;
import com.agente.atencion.repository.CodigoInvitacionRepository;
import com.agente.atencion.repository.PagoRepository;
import com.agente.atencion.repository.PlanPrecioRepository;
import com.agente.atencion.repository.TenantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class PagoService {

    private static final Logger log = LoggerFactory.getLogger(PagoService.class);
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LONGITUD_CODIGO = 12;
    private static final SecureRandom RND = new SecureRandom();
    private static final Set<EstadoPago> CONFIRMABLES = Set.of(EstadoPago.PENDIENTE, EstadoPago.RECHAZADO);

    private final PagoRepository pagoRepo;
    private final PlanPrecioRepository planPrecioRepo;
    private final TenantRepository tenantRepo;
    private final CodigoInvitacionRepository codigoRepo;
    private final SuscripcionService suscripcionService;
    private final CorreoService correoService;

    public PagoService(PagoRepository pagoRepo, PlanPrecioRepository planPrecioRepo, TenantRepository tenantRepo,
                       CodigoInvitacionRepository codigoRepo, SuscripcionService suscripcionService,
                       CorreoService correoService) {
        this.pagoRepo = pagoRepo;
        this.planPrecioRepo = planPrecioRepo;
        this.tenantRepo = tenantRepo;
        this.codigoRepo = codigoRepo;
        this.suscripcionService = suscripcionService;
        this.correoService = correoService;
    }

    @Transactional
    public Pago crearOrden(ProveedorPago proveedor, TipoCodigo plan, String tenantId, String email) {
        if (tenantId != null) validarTenantRenovable(tenantId);
        else if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresá un email para poder entregarte el código.");
        }

        PlanPrecio precio = planPrecioRepo.findById(plan)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "El plan no existe."));
        BigDecimal monto = "ARS".equals(proveedor.moneda) ? precio.getPrecioArs() : precio.getPrecioUsd();
        if (monto == null || monto.signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "El plan no tiene precio configurado para " + proveedor.moneda + ".");
        }

        Pago pago = new Pago();
        pago.setReferencia(UUID.randomUUID().toString());
        pago.setTenantId(tenantId);
        if (tenantId == null) pago.setEmail(email.trim().toLowerCase(Locale.ROOT));
        pago.setProveedor(proveedor);
        pago.setTipoPlan(plan);
        pago.setMonto(monto);
        pago.setMoneda(proveedor.moneda);
        pago.setEstado(EstadoPago.PENDIENTE);
        pago.setCreadoAt(LocalDateTime.now());
        return pagoRepo.save(pago);
    }

    @Transactional
    public Pago confirmarAprobado(String referencia, String externalId, BigDecimal montoPagado,
                                  String monedaPagada, String payload) {
        Pago pago = bloquear(referencia);

        if (!CONFIRMABLES.contains(pago.getEstado())) return pago;

        pagoRepo.findByProveedorAndExternalId(pago.getProveedor(), externalId)
            .filter(otro -> !otro.getId().equals(pago.getId()))
            .ifPresent(otro -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese pago ya está asociado a otra orden.");
            });

        pago.setExternalId(externalId);
        pago.setPayload(payload);
        boolean coincide = montoPagado != null && monedaPagada != null
            && pago.getMonto().compareTo(montoPagado) == 0
            && pago.getMoneda().equalsIgnoreCase(monedaPagada);
        if (!coincide) {
            log.error("Pago con monto o moneda distintos a la orden {}: esperado {} {}, recibido {} {} (revisar a mano)",
                referencia, pago.getMonto(), pago.getMoneda(), montoPagado, monedaPagada);
            pago.setEstado(EstadoPago.MONTO_INVALIDO);
            return pagoRepo.save(pago);
        }

        if (pago.getTenantId() != null) {
            suscripcionService.extender(pago.getTenantId(), pago.getTipoPlan(), pago.getMoneda());
        } else {
            pago.setCodigoGenerado(generarCodigo(pago.getTipoPlan()));
            if (pago.getEmail() != null) {
                correoService.encolar(TipoCorreo.CODIGO_ACCESO, pago.getReferencia(), pago.getEmail());
            }
        }
        pago.setEstado(EstadoPago.APROBADO);
        pago.setConfirmadoAt(LocalDateTime.now());
        return pagoRepo.save(pago);
    }

    @Transactional
    public Pago marcarRechazado(String referencia, String externalId, String payload) {
        Pago pago = bloquear(referencia);
        if (pago.getEstado() != EstadoPago.PENDIENTE) return pago;
        pago.setEstado(EstadoPago.RECHAZADO);
        pago.setPayload(payload);
        if (externalId != null
                && pagoRepo.findByProveedorAndExternalId(pago.getProveedor(), externalId).isEmpty()) {
            pago.setExternalId(externalId);
        }
        return pagoRepo.save(pago);
    }

    @Transactional
    public Pago marcarReembolsado(String referencia, String externalId, String payload) {
        Pago pago = bloquear(referencia);
        // Devolver otro cobro de la misma orden (por ejemplo, un pago doble) no anula el que la aprobó
        if (pago.getEstado() != EstadoPago.APROBADO || !Objects.equals(pago.getExternalId(), externalId)) return pago;
        pago.setEstado(EstadoPago.REEMBOLSADO);
        pago.setPayload(payload);
        anularCodigoSinUsar(pago);
        return pagoRepo.save(pago);
    }

    private void anularCodigoSinUsar(Pago pago) {
        CodigoInvitacion codigo = pago.getCodigoGenerado() == null ? null
            : codigoRepo.findWithLockByCodigo(pago.getCodigoGenerado()).orElse(null);
        if (codigo == null || codigo.isUsado()) {
            log.warn("Reembolso de la orden {} con el beneficio ya aplicado: revisar a mano (negocio: {})",
                pago.getReferencia(), pago.getTenantId() != null ? pago.getTenantId()
                    : codigo == null ? "desconocido" : codigo.getUsadoPorUsername());
            return;
        }
        codigo.setUsado(true);
        codigo.setUsadoPorUsername("reembolsado");
        codigo.setUsadoAt(LocalDateTime.now());
        codigoRepo.save(codigo);
    }

    @Transactional
    public Pago asociarExternalId(String referencia, String externalId) {
        Pago pago = bloquear(referencia);
        pago.setExternalId(externalId);
        return pagoRepo.save(pago);
    }

    @Transactional(readOnly = true)
    public Optional<Pago> buscarPorExternalId(ProveedorPago proveedor, String externalId) {
        return pagoRepo.findByProveedorAndExternalId(proveedor, externalId);
    }

    @Transactional(readOnly = true)
    public Optional<Pago> buscarPorCapturaPayPal(String idCaptura) {
        return pagoRepo.findFirstByProveedorAndPayloadContaining(ProveedorPago.PAYPAL, "capture_id=" + idCaptura + " ");
    }

    @Transactional(readOnly = true)
    public Pago obtenerPorReferencia(String referencia) {
        return pagoRepo.findByReferencia(referencia)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden de pago no encontrada."));
    }

    private Pago bloquear(String referencia) {
        Pago pago = pagoRepo.bloquearPorReferencia(referencia)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden de pago no encontrada."));
        // Con la fila ya bloqueada: la petición pudo haberla leído antes y Hibernate devolvería esa copia vieja
        pagoRepo.releer(pago);
        return pago;
    }

    private void validarTenantRenovable(String tenantId) {
        if (SuscripcionService.DEMO_SLUG.equals(tenantId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La barbería demo no se renueva.");
        }
        Tenant tenant = tenantRepo.findById(tenantId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Negocio no encontrado."));
        if (!tenant.isActivo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Barbería desactivada");
        }
    }

    private String generarCodigo(TipoCodigo plan) {
        String codigo;
        do {
            StringBuilder sb = new StringBuilder(plan.prefijo).append("-");
            for (int i = 0; i < LONGITUD_CODIGO; i++) sb.append(CHARS.charAt(RND.nextInt(CHARS.length())));
            codigo = sb.toString();
        } while (codigoRepo.existsById(codigo));
        CodigoInvitacion c = new CodigoInvitacion();
        c.setCodigo(codigo);
        c.setTipo(plan);
        c.setCreadoAt(LocalDateTime.now());
        codigoRepo.save(c);
        return codigo;
    }
}
