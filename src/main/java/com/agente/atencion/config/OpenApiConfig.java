package com.agente.atencion.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String ESQUEMA_CLAVE = "ApiKey";

    @Bean
    OpenAPI corteoOpenApi() {
        Schema<?> problema = new Schema<>().type("object")
            .addProperty("type", new Schema<String>().type("string").example("about:blank"))
            .addProperty("title", new Schema<String>().type("string").example("Conflict"))
            .addProperty("status", new Schema<Integer>().type("integer").example(409))
            .addProperty("detail", new Schema<String>().type("string").example("El horario ya no está disponible."));

        return new OpenAPI()
            .info(new Info()
                .title("Corteo - API de turnos")
                .version("1.0.0")
                .description("""
                    API para que otro sistema consulte servicios, barberos y disponibilidad, y reserve turnos en **una** barbería.

                    **Autenticación.** Cada barbería genera sus claves en el panel de administración (sección Integraciones). \
                    Se envía en la cabecera `X-API-Key`. La clave identifica a la barbería: nunca se indica en la URL. \
                    Usala solo desde tu servidor; no la incluyas en una página web ni en una app móvil.

                    **Reservas sin duplicados.** `POST /bookings` exige la cabecera `Idempotency-Key` (8 a 64 caracteres: letras, números, `_` y `-`). \
                    Si reintentás con la misma clave y el mismo cuerpo recibís la reserva original (200 y `Idempotent-Replayed: true`) en lugar de crear otra. \
                    Si cambiás el cuerpo con la misma clave recibís 422.

                    **Límites de uso.** 60 lecturas por minuto y 10 reservas por minuto por clave. Cada respuesta incluye `X-RateLimit-Limit` y `X-RateLimit-Remaining`. \
                    Al superarlos recibís 429 con `Retry-After` (segundos).

                    **Errores.** Siguen el formato `application/problem+json` (RFC 9457).

                    **Alcance.** Una clave solo lee las reservas que ella misma creó."""))
            .components(new Components()
                .addSecuritySchemes(ESQUEMA_CLAVE, new SecurityScheme()
                    .type(SecurityScheme.Type.APIKEY)
                    .in(SecurityScheme.In.HEADER)
                    .name("X-API-Key")
                    .description("Clave con formato `crt_live_...` generada en el panel de la barbería."))
                .addSchemas("Problem", problema))
            .addSecurityItem(new SecurityRequirement().addList(ESQUEMA_CLAVE));
    }

    @Bean
    OpenApiCustomizer erroresComunes() {
        return openApi -> {
            Content problema = new Content().addMediaType("application/problem+json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/Problem")));
            Header reintento = new Header().description("Segundos hasta poder reintentar.").schema(new Schema<Integer>().type("integer"));
            Header limite = new Header().description("Solicitudes permitidas por minuto para esta clave.").schema(new Schema<Integer>().type("integer"));
            Header restante = new Header().description("Solicitudes restantes en la ventana actual.").schema(new Schema<Integer>().type("integer"));

            openApi.getPaths().values().forEach(ruta -> ruta.readOperations().forEach(op -> {
                op.getResponses().addApiResponse("401", new ApiResponse()
                    .description("Clave ausente, inválida o revocada.").content(problema));
                op.getResponses().addApiResponse("403", new ApiResponse()
                    .description("La barbería no puede usar la API (cuenta inactiva, vencida o de demostración).").content(problema));
                op.getResponses().addApiResponse("429", new ApiResponse()
                    .description("Límite de uso superado.").content(problema)
                    .addHeaderObject("Retry-After", reintento)
                    .addHeaderObject("X-RateLimit-Limit", limite)
                    .addHeaderObject("X-RateLimit-Remaining", restante));
                op.getResponses().forEach((codigo, respuesta) -> {
                    if (codigo.startsWith("2")) {
                        respuesta.addHeaderObject("X-RateLimit-Limit", limite);
                        respuesta.addHeaderObject("X-RateLimit-Remaining", restante);
                    }
                });
            }));
        };
    }
}
