package com.agente.atencion.service.google;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Component
public class GoogleCalendarClient {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final RestClient http;

    @Autowired
    public GoogleCalendarClient() {
        this(GoogleOAuthClient.builderConTimeouts());
    }

    GoogleCalendarClient(RestClient.Builder builder) {
        this.http = builder.build();
    }

    public void crear(String accessToken, String eventoId, String titulo,
                      LocalDateTime inicio, LocalDateTime fin, ZoneId zona) {
        try {
            http.post().uri("https://www.googleapis.com/calendar/v3/calendars/primary/events")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("id", eventoId, "summary", titulo,
                    "start", momento(inicio, zona), "end", momento(fin, zona)))
                .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Conflict yaExiste) {
            // Un intento anterior sí llegó a Google: con el mismo identificador no se duplica
        }
    }

    public void actualizarTitulo(String accessToken, String eventoId, String titulo) {
        try {
            http.patch().uri("https://www.googleapis.com/calendar/v3/calendars/primary/events/{id}", eventoId)
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("summary", titulo))
                .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Gone borradoPorElDueno) {
            // Un 404 sí se reintenta: la creación puede estar todavía pendiente
        }
    }

    public void borrar(String accessToken, String eventoId) {
        try {
            http.delete().uri("https://www.googleapis.com/calendar/v3/calendars/primary/events/{id}", eventoId)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone yaNoEsta) {
            // El dueño lo borró a mano o nunca llegó a crearse
        }
    }

    private static Map<String, String> momento(LocalDateTime cuando, ZoneId zona) {
        return Map.of("dateTime", cuando.format(FECHA_HORA), "timeZone", zona.getId());
    }
}
