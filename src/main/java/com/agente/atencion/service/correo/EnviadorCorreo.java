package com.agente.atencion.service.correo;

public interface EnviadorCorreo {
    void enviar(String destinatario, String asunto, String cuerpo);
}
