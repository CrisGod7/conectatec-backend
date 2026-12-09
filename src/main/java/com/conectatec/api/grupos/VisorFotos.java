package com.conectatec.api.grupos;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.conectatec.api.archivos.VisorArchivos;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;
import com.conectatec.api.usuarios.UsuarioRepo;

/**
 * Quién puede ver la foto de perfil de alguien: él mismo, el administrador y quienes comparten
 * un grupo con él (el docente con sus alumnos y los compañeros entre sí).
 */
@Component
class VisorFotos implements VisorArchivos {

    private final GrupoRepo grupos;
    private final InscripcionRepo inscripciones;
    private final UsuarioRepo usuarios;

    VisorFotos(GrupoRepo grupos, InscripcionRepo inscripciones, UsuarioRepo usuarios) {
        this.grupos = grupos;
        this.inscripciones = inscripciones;
        this.usuarios = usuarios;
    }

    @Override
    public boolean puedeVer(String tipo, Long refId, Usuario usuario) {
        if (!"FOTO".equals(tipo)) return false;
        if (usuario.id.equals(refId) || usuario.rol == Rol.ADMIN) return true;
        Usuario otro = usuarios.findById(refId).orElse(null);
        if (otro == null) return false;
        Set<Long> mios = gruposDe(usuario);
        if (mios.isEmpty()) return false;
        Set<Long> suyos = gruposDe(otro);
        suyos.retainAll(mios);
        return !suyos.isEmpty();
    }

    private Set<Long> gruposDe(Usuario u) {
        Set<Long> ids = new HashSet<>();
        if (u.rol == Rol.DOCENTE) {
            grupos.findByDocenteIdOrderById(u.id).forEach(g -> ids.add(g.id));
        } else if (u.rol == Rol.ESTUDIANTE) {
            List<Inscripcion> lista = inscripciones.findByAlumnoIdOrderById(u.id);
            lista.forEach(i -> ids.add(i.grupoId));
        }
        return ids;
    }
}
