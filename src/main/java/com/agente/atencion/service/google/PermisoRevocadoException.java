package com.agente.atencion.service.google;

public class PermisoRevocadoException extends RuntimeException {
    public PermisoRevocadoException() {
        super("El permiso de Google fue revocado o venció");
    }
}
