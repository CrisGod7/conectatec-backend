package com.conectatec.api.comun;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class Texto {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    private Texto() {}

    public static LocalDate hoy() {
        return LocalDate.now(ZONA);
    }

    public static String fecha(LocalDate f) {
        return f == null ? null : f.format(FECHA);
    }

    public static LocalDate leerFecha(String s) {
        try {
            return LocalDate.parse(obligatorio(s, "fecha", 10), FECHA);
        } catch (DateTimeParseException e) {
            throw ApiException.invalido("La fecha debe ser dd/MM/aaaa");
        }
    }

    public static String obligatorio(String s, String campo, int max) {
        if (s == null || s.isBlank()) throw ApiException.invalido("Falta " + campo);
        if (s.trim().length() > max) throw ApiException.invalido(campo + ": máximo " + max + " caracteres");
        return s.trim();
    }

    public static String iniciales(String nombre) {
        StringBuilder r = new StringBuilder();
        for (String p : nombre.trim().split("\\s+")) {
            if (!p.isEmpty() && r.length() < 2) r.append(Character.toUpperCase(p.charAt(0)));
        }
        return r.toString();
    }
}
