# Google Calendar (etapa 3)

Los turnos de Corteo se copian al calendario de Google de la barbería. La sincronización es en un solo sentido: Corteo → Google.

## Conexión (OAuth 2.0, código de autorización)

```mermaid
sequenceDiagram
    participant A as Admin (navegador)
    participant C as Corteo (backend)
    participant G as Google
    A->>C: POST /api/v1/google/{tenant}/autorizacion
    C->>C: Guarda state (10 min, ligado a negocio y usuario)
    C-->>A: URL de autorización
    A->>G: Inicia sesión y acepta el permiso
    G->>C: GET /api/google/callback (code, state)
    C-->>A: Redirige al panel con code y state
    A->>C: POST /api/v1/google/{tenant}/conexion
    C->>G: Canjea el code
    G-->>C: refresh token
    C->>C: Lo guarda cifrado (AES-GCM)
```

## Sincronización

```mermaid
sequenceDiagram
    participant T as Reserva, reasignación, cancelación o baja
    participant DB as tareas_calendario
    participant J as CalendarioJob (cada 1 min)
    participant G as Google Calendar
    T->>DB: Anota la tarea en la misma transacción
    J->>DB: Lee las pendientes vencidas
    J->>G: Renueva el access token
    J->>G: Crea, actualiza o borra el evento
    alt Correcto
        J->>DB: HECHA
    else Falla pasajera
        J->>DB: Reprograma (1 min, 5 min, 30 min, 2 h); al quinto, FALLIDA
    else Permiso revocado
        J->>DB: FALLIDA y se desconecta la cuenta
    end
```

| Qué pasa en Corteo | Acción | Llamada a Google |
|---|---|---|
| Reserva nueva | `CREAR` | `POST events` con identificador propio |
| Cambio de barbero | `ACTUALIZAR` | `PATCH events/{id}` |
| Cancelación o eliminación del turno | `BORRAR` | `DELETE events/{id}` |
| Eliminación del barbero | `BORRAR` por cada turno | `DELETE events/{id}` |

## Decisiones

- **Cola en la base:** si Google falla, la reserva se guarda igual.
- **Identificador del evento generado por Corteo:** un reintento de `CREAR` recibe 409 y no duplica.
- **Borrar tolera 404 y 410:** si ya no está, el objetivo está cumplido.
- **Zona horaria:** se envía la hora local del turno junto con la zona del negocio.
- **`state` de un solo uso:** evita que alguien conecte una cuenta en un negocio ajeno.
- **La demo no se conecta:** sus credenciales son públicas.

## Configuración

| Variable | Para qué |
|---|---|
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Identifican a Corteo ante Google |
| `GOOGLE_TOKEN_KEY` | Cifra los refresh tokens. Si cambia, hay que volver a conectar |
| `GOOGLE_REDIRECT_URI` | Debe coincidir con la registrada en Google |
| `APP_PUBLIC_URL` | Dirección del panel a la que vuelve el navegador |

Con la app de Google en modo de prueba, solo entran los usuarios de prueba y el permiso vence a los 7 días.

## Límites conocidos

- Un calendario por barbería.
- Los cambios hechos en Google no vuelven a Corteo.
- Los turnos anteriores a la conexión no se copian.
- Eliminar una barbería desde el superadmin no borra su conexión con Google.
- Las tareas programadas suponen un solo servidor. Una reasignación simultánea con el envío de la anterior podría dejar el título viejo.
