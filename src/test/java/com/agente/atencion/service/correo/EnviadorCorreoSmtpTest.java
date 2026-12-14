package com.agente.atencion.service.correo;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.IOException;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EnviadorCorreoSmtpTest {

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final EnviadorCorreo enviador = new EnviadorCorreoSmtp(smtp, "remitente@correo.com");

    @Test
    void armaElMensajeConRemitenteDestinatarioAsuntoYCuerpo() {
        enviador.enviar("a@correo.com", "Asunto", "Cuerpo");

        ArgumentCaptor<SimpleMailMessage> mensaje = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(mensaje.capture());
        assertThat(mensaje.getValue().getFrom()).isEqualTo("remitente@correo.com");
        assertThat(mensaje.getValue().getTo()).containsExactly("a@correo.com");
        assertThat(mensaje.getValue().getSubject()).isEqualTo("Asunto");
        assertThat(mensaje.getValue().getText()).isEqualTo("Cuerpo");
    }

    @Test
    void unaContrasenaIncorrectaLlegaComoErrorParaReintentar() {
        doThrow(new MailAuthenticationException("credenciales inválidas")).when(smtp).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> enviador.enviar("a@correo.com", "Asunto", "Cuerpo"))
            .isInstanceOf(MailAuthenticationException.class);
    }

    @Test
    void conElServidorCaidoLanzaError() throws IOException {
        JavaMailSenderImpl sinServidor = new JavaMailSenderImpl();
        sinServidor.setHost("127.0.0.1");
        try (ServerSocket libre = new ServerSocket(0)) {
            sinServidor.setPort(libre.getLocalPort());
        }

        assertThatThrownBy(() -> new EnviadorCorreoSmtp(sinServidor, "remitente@correo.com")
            .enviar("a@correo.com", "Asunto", "Cuerpo"))
            .isInstanceOf(MailSendException.class);
    }
}
