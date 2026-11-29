package com.agente.atencion.entity;

public enum TipoCodigo {
    PLAN_EMPRENDEDOR(1, "EMP", 6,  12, 10),
    PLAN_PROFESIONAL(1, "PRO", 15, 25, -1); // -1 = ilimitado

    public final int    meses;
    public final String prefijo;
    public final int    maxBarberos;
    public final int    maxServicios;
    public final int    maxFotos;    // -1 = sin límite

    TipoCodigo(int meses, String prefijo, int maxBarberos, int maxServicios, int maxFotos) {
        this.meses        = meses;
        this.prefijo      = prefijo;
        this.maxBarberos  = maxBarberos;
        this.maxServicios = maxServicios;
        this.maxFotos     = maxFotos;
    }
}
