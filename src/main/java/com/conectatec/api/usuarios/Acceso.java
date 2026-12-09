package com.conectatec.api.usuarios;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.conectatec.api.comun.ApiException;

/** Emite, comprueba y revoca los tokens de sesión. */
@Service
public class Acceso {

    private static final Duration VIGENCIA = Duration.ofDays(7);
    private final SesionRepo sesiones;
    private final UsuarioRepo usuarios;
    private final SecureRandom azar = new SecureRandom();

    /** Evita dos consultas a la base en cada petición; se vacía cuando cambia una cuenta o se cierra sesión. */
    private static final Duration MEMORIA = Duration.ofSeconds(30);
    private record Recordada(Usuario usuario, Instant sesionExpira, Instant caduca) {}
    private final Map<String, Recordada> recordadas = new ConcurrentHashMap<>();

    public static final Duration VIGENCIA_SESION = VIGENCIA;

    Acceso(SesionRepo sesiones, UsuarioRepo usuarios) {
        this.sesiones = sesiones;
        this.usuarios = usuarios;
    }

    String abrir(Usuario u) {
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Sesion s = new Sesion();
        s.tokenHash = hash(token);
        s.usuarioId = u.id;
        s.expira = Instant.now().plus(VIGENCIA);
        sesiones.save(s);
        return token;
    }

    void cerrar(String authorization) {
        invalidar();
        if (authorization != null && authorization.startsWith("Bearer ")) {
            sesiones.findById(hash(authorization.substring(7))).ifPresent(sesiones::delete);
        }
    }

    /** Usuario de la sesión; 401 si no hay sesión válida y 403 si su rol no está entre los permitidos. */
    public Usuario exigir(String authorization, Rol... permitidos) {
        ApiException sinSesion = new ApiException(HttpStatus.UNAUTHORIZED, "Inicia sesión de nuevo");
        if (authorization == null || !authorization.startsWith("Bearer ")) throw sinSesion;
        String clave = hash(authorization.substring(7));
        Instant ahora = Instant.now();
        Recordada memo = recordadas.get(clave);
        Usuario u;
        if (memo != null && memo.caduca().isAfter(ahora) && memo.sesionExpira().isAfter(ahora)) {
            u = memo.usuario();
        } else {
            Sesion s = sesiones.findById(clave).filter(x -> x.expira.isAfter(ahora)).orElseThrow(() -> sinSesion);
            u = usuarios.findById(s.usuarioId).filter(x -> x.activo).orElseThrow(() -> sinSesion);
            recordadas.put(clave, new Recordada(u, s.expira, ahora.plus(MEMORIA)));
        }
        for (Rol r : permitidos) {
            if (u.rol == r) return u;
        }
        if (permitidos.length == 0) return u;
        throw new ApiException(HttpStatus.FORBIDDEN, "No tienes permiso para esta operación");
    }

    /** Olvida las sesiones en memoria: cambió un rol, se desactivó o eliminó una cuenta, o se cerró una sesión. */
    public void invalidar() {
        recordadas.clear();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
