package com.conectatec.api.usuarios;

import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.conectatec.api.comun.ApiException;

/** Administración de cuentas. */
@RestController
@RequestMapping("/api/usuarios")
class UsuarioController {

    record UsuarioDto(Long id, String nombre, String correo, String numeroControl, String rol, boolean activo) {
        static UsuarioDto de(Usuario u) {
            return new UsuarioDto(u.id, u.nombreCompleto(), u.correo, u.numeroControl, u.rol.name(), u.activo);
        }
    }

    record Cambio(Rol rol, Boolean activo) {}

    private final UsuarioRepo usuarios;
    private final Acceso acceso;

    UsuarioController(UsuarioRepo usuarios, Acceso acceso) {
        this.usuarios = usuarios;
        this.acceso = acceso;
    }

    @GetMapping
    List<UsuarioDto> lista(@RequestHeader("Authorization") String auth) {
        acceso.exigir(auth, Rol.ADMIN);
        return usuarios.findAll().stream().map(UsuarioDto::de).toList();
    }

    @PatchMapping("/{id}")
    UsuarioDto cambiar(@RequestHeader("Authorization") String auth, @PathVariable Long id, @RequestBody Cambio c) {
        Usuario admin = acceso.exigir(auth, Rol.ADMIN);
        if (admin.id.equals(id)) throw ApiException.invalido("No puedes cambiar tu propia cuenta");
        Usuario u = usuarios.findById(id).orElseThrow(() -> ApiException.noEncontrado("el usuario"));
        if (c.rol() != null) u.rol = c.rol();
        if (c.activo() != null) u.activo = c.activo();
        UsuarioDto dto = UsuarioDto.de(usuarios.save(u));
        acceso.invalidar();
        return dto;
    }
}
