package com.agente.atencion.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    private final OpenApiConfig config = new OpenApiConfig();

    @Test
    void declaraElEsquemaDeClaveEnCabecera() {
        OpenAPI api = config.corteoOpenApi();

        SecurityScheme esquema = api.getComponents().getSecuritySchemes().get(OpenApiConfig.ESQUEMA_CLAVE);
        assertThat(esquema.getType()).isEqualTo(SecurityScheme.Type.APIKEY);
        assertThat(esquema.getIn()).isEqualTo(SecurityScheme.In.HEADER);
        assertThat(esquema.getName()).isEqualTo("X-API-Key");
        assertThat(api.getSecurity()).anyMatch(r -> r.containsKey(OpenApiConfig.ESQUEMA_CLAVE));
    }

    @Test
    void laDescripcionExplicaIdempotenciaYLimites() {
        String descripcion = config.corteoOpenApi().getInfo().getDescription();

        assertThat(descripcion).contains("Idempotency-Key").contains("429").contains("Retry-After");
    }

    @Test
    void agregaLosErroresComunesATodaOperacion() {
        OpenAPI api = new OpenAPI().paths(new Paths().addPathItem("/api/public/v1/barbers",
            new PathItem().get(new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("ok"))))));

        config.erroresComunes().customise(api);

        ApiResponses respuestas = api.getPaths().get("/api/public/v1/barbers").getGet().getResponses();
        assertThat(respuestas).containsKeys("200", "401", "403", "429");
        assertThat(respuestas.get("429").getHeaders()).containsKeys("Retry-After", "X-RateLimit-Limit", "X-RateLimit-Remaining");
        assertThat(respuestas.get("200").getHeaders()).containsKeys("X-RateLimit-Limit", "X-RateLimit-Remaining");
        assertThat(respuestas.get("401").getContent()).containsKey("application/problem+json");
    }
}
