package com.conectatec.api.grupos;

import java.util.List;

import org.springframework.stereotype.Service;

import com.conectatec.api.comun.ApiException;
import com.conectatec.api.usuarios.Usuario;
import com.conectatec.api.usuarios.UsuarioRepo;

/** Consultas y reglas de pertenencia que también usa el módulo tareas. */
@Service
public class Grupos {

    private final GrupoRepo grupos;
    private final InscripcionRepo inscripciones;
    private final UsuarioRepo usuarios;

    Grupos(GrupoRepo grupos, InscripcionRepo inscripciones, UsuarioRepo usuarios) {
        this.grupos = grupos;
        this.inscripciones = inscripciones;
        this.usuarios = usuarios;
    }

    /** Responde 404 también si el grupo es de otro docente, para no revelar que existe. */
    public Grupo delDocente(Long grupoId, Usuario docente) {
        return grupos.findById(grupoId).filter(g -> g.docenteId.equals(docente.id))
                .orElseThrow(() -> ApiException.noEncontrado("el grupo"));
    }

    public Grupo delAlumno(Long grupoId, Usuario alumno) {
        inscripciones.findByGrupoIdAndAlumnoId(grupoId, alumno.id)
                .orElseThrow(() -> ApiException.noEncontrado("el grupo"));
        return grupos.findById(grupoId).orElseThrow(() -> ApiException.noEncontrado("el grupo"));
    }

    public Grupo porId(Long id) {
        return grupos.findById(id).orElseThrow(() -> ApiException.noEncontrado("el grupo"));
    }

    public List<Grupo> deDocente(Usuario docente) {
        return grupos.findByDocenteIdOrderById(docente.id);
    }

    public List<Grupo> deAlumno(Usuario alumno) {
        return inscripciones.findByAlumnoIdOrderById(alumno.id).stream()
                .map(i -> grupos.findById(i.grupoId).orElseThrow()).toList();
    }

    public List<Usuario> alumnos(Long grupoId) {
        return inscripciones.findByGrupoIdOrderById(grupoId).stream()
                .map(i -> usuarios.findById(i.alumnoId).orElseThrow()).toList();
    }

    public Usuario docente(Grupo g) {
        return usuarios.findById(g.docenteId).orElseThrow();
    }
}
