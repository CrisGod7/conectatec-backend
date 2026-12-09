package com.conectatec.api.usuarios;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Cuentas iniciales de admin, docente y alumno. */
@Component
class Semilla implements CommandLineRunner {

    private final UsuarioRepo usuarios;
    private final String password;

    Semilla(UsuarioRepo usuarios, @Value("${conectatec.semilla-password}") String password) {
        this.usuarios = usuarios;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (password.isBlank()) return;
        crear("Luis Miguel", "Ramírez", "ADM001", "admin@conectatec.mx", Rol.ADMIN);
        crear("Carlos", "Bautista", "DOC001", "docente@conectatec.mx", Rol.DOCENTE);
        crear("Ana", "López Ruiz", "L20010001", "alumno@conectatec.mx", Rol.ESTUDIANTE);
    }

    private void crear(String nombre, String apellidos, String control, String correo, Rol rol) {
        if (usuarios.existsByCorreoOrNumeroControl(correo, control)) return;
        Usuario u = new Usuario();
        u.nombre = nombre;
        u.apellidos = apellidos;
        u.numeroControl = control;
        u.correo = correo;
        u.rol = rol;
        u.creado = java.time.Instant.now();
        u.passwordHash = new BCryptPasswordEncoder().encode(password);
        usuarios.save(u);
    }
}
