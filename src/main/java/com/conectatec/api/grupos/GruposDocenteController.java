package com.conectatec.api.grupos;

import java.security.SecureRandom;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.comun.Texto;
import com.conectatec.api.usuarios.Acceso;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;

@RestController
@RequestMapping("/api/docente/grupos")
class GruposDocenteController {

    record Nuevo(String nombre, String materia, String descripcion) {}
    record GrupoDto(Long id, String nombre, String materia, int totalAlumnos, String fechaCreacion,
                    String codigoUnion, boolean activo, int totalTareas, int porCalificar) {}
    record MiembroDto(Long id, String nombre, String iniciales, String correo, String matricula) {}

    // Sin 0/O ni 1/I para que el código se pueda dictar
    private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final GrupoRepo repo;
    private final Grupos grupos;
    private final Acceso acceso;
    private final ResumenTareas tareas;
    private final SecureRandom azar = new SecureRandom();

    GruposDocenteController(GrupoRepo repo, Grupos grupos, Acceso acceso, ResumenTareas tareas) {
        this.repo = repo;
        this.grupos = grupos;
        this.acceso = acceso;
        this.tareas = tareas;
    }

    @GetMapping
    List<GrupoDto> lista(@RequestHeader("Authorization") String auth) {
        return grupos.deDocente(docente(auth)).stream().map(this::dto).toList();
    }

    @GetMapping("/{id}")
    GrupoDto detalle(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        return dto(grupos.delDocente(id, docente(auth)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GrupoDto crear(@RequestHeader("Authorization") String auth, @RequestBody Nuevo n) {
        Grupo g = new Grupo();
        g.docenteId = docente(auth).id;
        g.nombre = Texto.obligatorio(n.nombre(), "nombre", 100);
        g.materia = Texto.obligatorio(n.materia(), "materia", 100);
        g.descripcion = n.descripcion() == null || n.descripcion().isBlank()
                ? null : Texto.obligatorio(n.descripcion(), "descripción", 300);
        g.creado = Texto.hoy();
        do {
            g.codigo = codigo();
        } while (repo.findByCodigo(g.codigo).isPresent());
        return dto(repo.save(g));
    }

    @GetMapping("/{id}/miembros")
    List<MiembroDto> miembros(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        grupos.delDocente(id, docente(auth));
        return grupos.alumnos(id).stream()
                .map(u -> new MiembroDto(u.id, u.nombreCompleto(), Texto.iniciales(u.nombreCompleto()),
                        u.correo, u.numeroControl))
                .toList();
    }

    private Usuario docente(String auth) {
        return acceso.exigir(auth, Rol.DOCENTE);
    }

    private String codigo() {
        StringBuilder c = new StringBuilder("TC-");
        for (int i = 0; i < 4; i++) c.append(LETRAS.charAt(azar.nextInt(LETRAS.length())));
        return c.toString();
    }

    private GrupoDto dto(Grupo g) {
        return new GrupoDto(g.id, g.nombre, g.materia, grupos.alumnos(g.id).size(), Texto.fecha(g.creado),
                g.codigo, g.activo, tareas.totalTareas(g.id), tareas.porCalificar(g.id));
    }
}
