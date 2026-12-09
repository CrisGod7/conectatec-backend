package com.conectatec.api.usuarios;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.comun.ApiException;
import com.conectatec.api.comun.Texto;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    record Login(String username, String password) {}
    record Registro(String nombre, String apellidos, String numeroControl, String email, String password) {}
    record SesionDto(String token, String rol, String nombre, String correo) {}

    private final UsuarioRepo usuarios;
    private final Acceso acceso;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

    AuthController(UsuarioRepo usuarios, Acceso acceso) {
        this.usuarios = usuarios;
        this.acceso = acceso;
    }

    @PostMapping("/login")
    SesionDto login(@RequestBody Login l) {
        String correo = Texto.obligatorio(l.username(), "correo", 150).toLowerCase(Locale.ROOT);
        Usuario u = usuarios.findByCorreo(correo)
                .filter(x -> x.activo && l.password() != null && bcrypt.matches(l.password(), x.passwordHash))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos"));
        return sesion(u);
    }

    /** El autorregistro siempre crea alumnos. */
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    SesionDto registro(@RequestBody Registro r) {
        String password = r.password() == null ? "" : r.password();
        if (password.length() < 8 || password.length() > 72) {
            throw ApiException.invalido("La contraseña debe tener entre 8 y 72 caracteres");
        }
        Usuario u = new Usuario();
        u.nombre = Texto.obligatorio(r.nombre(), "nombre", 100);
        u.apellidos = Texto.obligatorio(r.apellidos(), "apellidos", 150);
        u.numeroControl = Texto.obligatorio(r.numeroControl(), "número de control", 20);
        u.correo = Texto.obligatorio(r.email(), "correo", 150).toLowerCase(Locale.ROOT);
        if (!u.correo.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw ApiException.invalido("Correo no válido");
        if (usuarios.existsByCorreoOrNumeroControl(u.correo, u.numeroControl)) {
            throw new ApiException(HttpStatus.CONFLICT, "El correo o número de control ya está registrado");
        }
        u.passwordHash = bcrypt.encode(password);
        u.rol = Rol.ESTUDIANTE;
        u.creado = java.time.Instant.now();
        return sesion(usuarios.save(u));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        acceso.cerrar(authorization);
    }

    private SesionDto sesion(Usuario u) {
        return new SesionDto(acceso.abrir(u), u.rol.name(), u.nombreCompleto(), u.correo);
    }
}
