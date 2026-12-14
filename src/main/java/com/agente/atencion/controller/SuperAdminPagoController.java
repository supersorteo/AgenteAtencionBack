package com.agente.atencion.controller;

import com.agente.atencion.entity.EstadoPago;
import com.agente.atencion.entity.Pago;
import com.agente.atencion.entity.ProveedorPago;
import com.agente.atencion.entity.TipoCodigo;
import com.agente.atencion.repository.PagoRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/superadmin/pagos")
public class SuperAdminPagoController {

    record PagoResumen(String referencia, LocalDateTime creadoAt, ProveedorPago proveedor, TipoCodigo plan,
                       BigDecimal monto, String moneda, EstadoPago estado, String email, String tenantId,
                       String codigo) {}

    private final PagoRepository pagos;

    public SuperAdminPagoController(PagoRepository pagos) {
        this.pagos = pagos;
    }

    @GetMapping
    public List<PagoResumen> listar(@RequestParam(required = false) String email) {
        List<Pago> encontrados = email == null || email.isBlank()
            ? pagos.findTop100ByOrderByCreadoAtDesc()
            : pagos.findTop100ByEmailContainingIgnoreCaseOrderByCreadoAtDesc(email.trim());
        return encontrados.stream()
            .map(p -> new PagoResumen(p.getReferencia(), p.getCreadoAt(), p.getProveedor(), p.getTipoPlan(),
                p.getMonto(), p.getMoneda(), p.getEstado(), p.getEmail(), p.getTenantId(), p.getCodigoGenerado()))
            .toList();
    }
}
