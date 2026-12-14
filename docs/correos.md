# Correos (etapa 2)

Envío del código de acceso, la confirmación del turno y el recordatorio, con reintentos.

## Flujo

```mermaid
sequenceDiagram
    participant O as Origen (pago, reserva o recordatorio)
    participant DB as Tabla correos
    participant J as CorreoEnvioJob (cada 1 min)
    participant G as Gmail SMTP
    O->>DB: Encola PENDIENTE en la misma transacción
    J->>DB: Lee los pendientes vencidos
    J->>J: Arma el texto; si ya no vale, CANCELADO
    J->>G: Envía
    alt Gmail acepta
        J->>DB: ENVIADO
    else Falla
        J->>DB: Reprograma (1 min, 5 min, 30 min, 2 h); al quinto, FALLIDO
    end
```

## Tipos

| Tipo | Se encola | Se cancela si |
|---|---|---|
| `CODIGO_ACCESO` | Al aprobar un alta | La orden ya no está `APROBADO` |
| `CONFIRMACION_TURNO` | Al reservar con email | El turno se canceló o ya pasó |
| `RECORDATORIO_TURNO` | `RecordatorioJob`, 24 h antes | El turno se canceló o ya pasó |

## Decisiones

- **Cola en la base (outbox):** un proveedor caído no afecta al pago ni a la reserva.
- **No se guarda el texto:** se arma al enviar, con el estado actual.
- **`UNIQUE (tipo, referencia)`:** un correo por tipo y origen.
- **Al menos una vez:** si el proceso cae entre enviar y guardar, el correo sale dos veces.
- **Abuso:** reservar no requiere cuenta. El correo no lleva texto escrito por quien reserva, hay un máximo de 3 confirmaciones por dirección en 24 h y la demo no envía.
- **Recordatorio:** usa la zona horaria del negocio; no se envía si se reservó con menos de 24 h o si no hubo confirmación.

## Configuración

| Variable | Uso |
|---|---|
| `MAIL_FROM`, `MAIL_USERNAME` | Cuenta de Gmail que envía |
| `MAIL_PASSWORD` | Contraseña de aplicación |
| `CORREO_ENABLED` | Activa el envío y los recordatorios; en producción está apagado por defecto |
| `MAIL_SENDER` | Solo en producción: `smtp` envía; otro valor simula |

En local, el modo se cambia con `mail.sender`. Railway solo permite SMTP desde el plan Pro.

## Límites

- Un solo servidor: con dos, habría que bloquear las filas (`FOR UPDATE SKIP LOCKED`).
- `ENVIADO` significa que Gmail aceptó el correo, no que llegó.
- Los `FALLIDO` no se reintentan solos ni tienen pantalla.
- Antes de publicar, mencionar en los términos el uso del email.
