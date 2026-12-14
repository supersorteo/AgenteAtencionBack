package com.agente.atencion.service.correo;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public class EnviadorCorreoSmtp implements EnviadorCorreo {

    private final JavaMailSender smtp;
    private final String remitente;

    public EnviadorCorreoSmtp(JavaMailSender smtp, String remitente) {
        this.smtp = smtp;
        this.remitente = remitente;
    }

    @Override
    public void enviar(String destinatario, String asunto, String cuerpo) {
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(remitente);
        mensaje.setTo(destinatario);
        mensaje.setSubject(asunto);
        mensaje.setText(cuerpo);
        smtp.send(mensaje);
    }
}
