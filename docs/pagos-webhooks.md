# Pagos y webhooks (etapa 1)

Cómo se confirma un pago de Mercado Pago o PayPal y cómo se entrega el código de acceso.

## Flujo

```mermaid
sequenceDiagram
    participant C as Cliente
    participant F as Frontend
    participant B as Backend
    participant P as Pasarela
    C->>F: Elige plan (y email si es alta nueva)
    F->>B: POST /api/pagos/{proveedor}/orden
    B->>B: Orden PENDIENTE con monto fijado en el servidor
    B->>P: Crea el checkout
    C->>P: Paga
    par Vuelta del navegador
        F->>B: verificar (MP) o capturar (PayPal)
    and Webhook
        P->>B: POST /api/pagos/webhook/{proveedor}
    and Conciliación cada 15 min
        B->>B: Toma órdenes PENDIENTE
    end
    B->>P: Consulta el estado real
    B->>B: confirmarAprobado (bloquea, relee, compara monto)
    B-->>F: Código (alta) o suscripción extendida (renovación)
```

Los tres caminos terminan en `PagoService.confirmarAprobado`. Es el único lugar que genera códigos.

## Estados de una orden

| Estado | Significado |
|---|---|
| `PENDIENTE` | Creada, sin confirmación |
| `APROBADO` | Cobrada; código generado o suscripción extendida |
| `RECHAZADO` | La pasarela la rechazó; todavía puede aprobarse |
| `MONTO_INVALIDO` | El monto o la moneda no coinciden con la orden |
| `REEMBOLSADO` | Devuelta; el código sin usar queda anulado |

`PagoLimpiezaJob` borra a las 04:30 UTC las órdenes `PENDIENTE` de más de 30 días.

## Las cuatro defensas

| Problema | Defensa | Dónde |
|---|---|---|
| Aviso falso | Firma HMAC (MP) o verificación contra la API (PayPal), y consulta del pago a la pasarela | `MercadoPagoWebhookValidator`, `PayPalService` |
| Aviso repetido o simultáneo | Bloqueo de fila, relectura y cambio solo desde un estado confirmable | `PagoService.bloquear` |
| Aviso que falla | Respuesta 5xx para que la pasarela reintente; queda `FALLIDO` en `webhook_eventos` | `WebhookEventoService` |
| Aviso que nunca llega | Consulta cada 15 min las órdenes `PENDIENTE` de 10 min a 3 días (máximo 50) | `PagoConciliacionJob` |

### Por qué hace falta releer después de bloquear

Con `open-in-view=true` la petición puede haber leído la orden antes del bloqueo, y Hibernate devuelve esa copia en memoria aunque la base ya cambió. En una prueba local, 10 avisos simultáneos generaron 9 códigos. Ahora `bloquear` relee la fila y `spring.jpa.open-in-view=false`.

### Bitácora de avisos

- PayPal: un evento ya `PROCESADO` se omite, porque su identificador viene verificado.
- Mercado Pago: nunca se omite, porque la firma no cubre el cuerpo y alguien podría repetir un identificador para que se ignore un aviso real. La duplicación la evita el estado de la orden.

## Comprador que perdió el código

Superadmin > pestaña **Pagos** > buscar por email. Las órdenes anteriores a esta etapa no tienen email.

## Antes de publicar

- [ ] Desplegar backend y frontend juntos: la orden de alta ahora exige email.
- [ ] Suscribir en PayPal: `CHECKOUT.ORDER.APPROVED`, `PAYMENT.CAPTURE.COMPLETED`, `PAYMENT.CAPTURE.REFUNDED`, `PAYMENT.CAPTURE.REVERSED`.
- [ ] Mientras las credenciales sean de prueba: `MP_ENABLED=false` y `PAYPAL_ENABLED=false` en Railway, o un pago ficticio entrega un código real.
- [ ] Al pasar a live: `PAYPAL_BASE_URL=https://api-m.paypal.com`.
- [ ] Informar en los términos el uso del email.

## Sin verificar

Nunca se probó con un pago real de sandbox, con webhooks enviados por las pasarelas ni con reembolsos. Las pruebas usaron dobles y una pasarela simulada en local. Falta una cuenta de Mercado Pago y una de PayPal.

## Preguntas de entrevista

1. ¿Por qué no alcanza con confirmar el pago cuando el navegador vuelve de la pasarela?
2. ¿Qué demuestra una firma HMAC válida y qué no demuestra?
3. Llegan dos avisos iguales al mismo tiempo: ¿qué impide que se generen dos códigos?
4. ¿Qué código HTTP devolvés cuando no pudiste procesar un aviso, y por qué no 200?
5. Si el servidor estuvo caído y la pasarela dejó de reintentar, ¿cómo se recupera el pago?
