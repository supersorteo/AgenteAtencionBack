package com.agente.atencion.service;

import java.util.Locale;

public final class FormatoPrecio {

    private FormatoPrecio() {}

    public static String formatear(Double precio, String moneda) {
        if (precio == null) return "precio a consultar";
        String codigo = moneda == null || moneda.isBlank() ? "UYU" : moneda;
        String simbolo = codigo.equals("PEN") ? "S/." : "$";
        // El formato alemán separa los miles con punto, igual que la landing
        return simbolo + String.format(Locale.GERMANY, "%,d", Math.round(precio)) + " " + codigo;
    }
}
