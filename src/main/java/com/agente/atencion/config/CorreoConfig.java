package com.agente.atencion.config;

import com.agente.atencion.service.correo.EnviadorCorreo;
import com.agente.atencion.service.correo.EnviadorCorreoSimulado;
import com.agente.atencion.service.correo.EnviadorCorreoSmtp;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration
public class CorreoConfig {

    // Con smtp y sin contraseña el envío falla a la vista; caer en el simulado marcaría ENVIADO algo que nadie recibe
    @Bean
    EnviadorCorreo enviadorCorreo(@Value("${mail.sender:simulado}") String modo,
                                  @Value("${mail.from:}") String remitente,
                                  ObjectProvider<JavaMailSender> smtp) {
        return "smtp".equalsIgnoreCase(modo)
            ? new EnviadorCorreoSmtp(smtp.getObject(), remitente)
            : new EnviadorCorreoSimulado();
    }
}
