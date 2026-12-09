package com.conectatec.api.grupos;

import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.comun.ApiException;
import com.conectatec.api.comun.Texto;
import com.conectatec.api.usuarios.Acceso;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;

@RestController
@RequestMapping("/api/estudiante/grupos")
class GruposAlumnoController {

    record Unirse(String codigo) {}
    record GrupoDto(Long id, String nombre, String materia, String docente, String inicialesDocente,
                    int totalAlumnos, String fechaUnion) {}

    private final GrupoRepo repo;
    private final InscripcionRepo inscripciones;
    private final Grupos grupos;
    private final Acceso acceso;

    GruposAlumnoController(GrupoRepo repo, InscripcionRepo inscripciones, Grupos grupos, Acceso acceso) {
        this.repo = repo;
        this.inscripciones = inscripciones;
        this.grupos = grupos;
        this.acceso = acceso;
    }

    @GetMapping
    List<GrupoDto> lista(@RequestHeader("Authorization") String auth) {
        Usuario a = alumno(auth);
        return grupos.deAlumno(a).stream().map(g -> dto(g, a)).toList();
    }

    @GetMapping("/{id}")
    GrupoDto detalle(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        Usuario a = alumno(auth);
        return dto(grupos.delAlumno(id, a), a);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GrupoDto unirse(@RequestHeader("Authorization") String auth, @RequestBody Unirse u) {
        Usuario a = alumno(auth);
        String codigo = Texto.obligatorio(u.codigo(), "código", 20).toUpperCase(Locale.ROOT);
        Grupo g = repo.findByCodigo(codigo).filter(x -> x.activo)
                .orElseThrow(() -> ApiException.noEncontrado("un grupo con ese código"));
        if (inscripciones.findByGrupoIdAndAlumnoId(g.id, a.id).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Ya perteneces a este grupo");
        }
        Inscripcion i = new Inscripcion();
        i.grupoId = g.id;
        i.alumnoId = a.id;
        i.fecha = Texto.hoy();
        inscripciones.save(i);
        return dto(g, a);
    }

    private Usuario alumno(String auth) {
        return acceso.exigir(auth, Rol.ESTUDIANTE);
    }

    private GrupoDto dto(Grupo g, Usuario alumno) {
        String docente = grupos.docente(g).nombreCompleto();
        String fecha = inscripciones.findByGrupoIdAndAlumnoId(g.id, alumno.id)
                .map(i -> Texto.fecha(i.fecha)).orElse(null);
        return new GrupoDto(g.id, g.nombre, g.materia, docente, Texto.iniciales(docente),
                grupos.alumnos(g.id).size(), fecha);
    }
}
