package com.agente.atencion.service.correo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EnviadorCorreoSimulado implements EnviadorCorreo {

    private static final Logger log = LoggerFactory.getLogger(EnviadorCorreoSimulado.class);

    // El cuerpo lleva el código de acceso y el destinatario es un dato personal: ninguno va entero al log
    @Override
    public void enviar(String destinatario, String asunto, String cuerpo) {
        log.info("Correo simulado a {}: {}", destinatario.replaceAll("(?<=.).*(?=@)", "***"), asunto);
    }
}
