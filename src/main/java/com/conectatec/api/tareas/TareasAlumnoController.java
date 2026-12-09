package com.conectatec.api.tareas;

import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.archivos.Archivos;
import com.conectatec.api.comun.ApiException;
import com.conectatec.api.comun.Texto;
import com.conectatec.api.grupos.Grupo;
import com.conectatec.api.grupos.Grupos;
import com.conectatec.api.usuarios.Acceso;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;

@RestController
@RequestMapping("/api/estudiante")
class TareasAlumnoController {

    record Envio(String texto, List<Long> archivos) {}
    record ResumenDto(int totalGrupos, int tareasPendientes, int tareasEntregadas, int tareasCalificadas,
                      double promedioGeneral, List<Vistas.TareaAlumnoDto> proximasTareas) {}

    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final Grupos grupos;
    private final Vistas vistas;
    private final Archivos archivos;
    private final Acceso acceso;

    TareasAlumnoController(TareaRepo tareas, EntregaRepo entregas, Grupos grupos, Vistas vistas, Archivos archivos, Acceso acceso) {
        this.archivos = archivos;
        this.tareas = tareas;
        this.entregas = entregas;
        this.grupos = grupos;
        this.vistas = vistas;
        this.acceso = acceso;
    }

    @GetMapping("/tareas")
    List<Vistas.TareaAlumnoDto> todas(@RequestHeader("Authorization") String auth) {
        return todasDe(alumno(auth), null);
    }

    @GetMapping("/grupos/{grupoId}/tareas")
    List<Vistas.TareaAlumnoDto> porGrupo(@RequestHeader("Authorization") String auth, @PathVariable Long grupoId) {
        Usuario a = alumno(auth);
        return deGrupo(grupos.delAlumno(grupoId, a), a, entregasDe(a));
    }

    @GetMapping("/tareas/{tareaId}")
    Vistas.TareaAlumnoDto detalle(@RequestHeader("Authorization") String auth, @PathVariable Long tareaId) {
        Usuario a = alumno(auth);
        Tarea t = buscar(tareaId);
        return vistas.paraAlumno(t, grupos.delAlumno(t.grupoId, a), a);
    }

    /** Se puede volver a entregar mientras no esté calificada ni vencida. */
    @PutMapping("/tareas/{tareaId}/entrega")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void entregar(@RequestHeader("Authorization") String auth, @PathVariable Long tareaId, @RequestBody Envio envio) {
        Usuario a = alumno(auth);
        Tarea t = buscar(tareaId);
        grupos.delAlumno(t.grupoId, a);
        if (t.vence.isBefore(Texto.hoy())) throw ApiException.invalido("La fecha de entrega ya pasó");
        Entrega e = entregas.findByTareaIdAndAlumnoId(tareaId, a.id).orElseGet(Entrega::new);
        if (e.calificacion != null) throw new ApiException(HttpStatus.CONFLICT, "La entrega ya está calificada");
        e.tareaId = tareaId;
        e.alumnoId = a.id;
        boolean conArchivos = envio.archivos() != null && !envio.archivos().isEmpty();
        e.comentario = conArchivos && (envio.texto() == null || envio.texto().isBlank())
                ? "Archivos adjuntos" : Texto.obligatorio(envio.texto(), "la respuesta", 2000);
        e.fecha = Texto.hoy();
        e.actualizado = java.time.Instant.now();
        e = entregas.save(e);
        archivos.vincular(envio.archivos(), "ENTREGA", e.id, a);
    }

    @GetMapping("/resumen")
    ResumenDto resumen(@RequestHeader("Authorization") String auth) {
        Usuario alumno = alumno(auth);
        List<Grupo> misGrupos = grupos.deAlumno(alumno);
        List<Vistas.TareaAlumnoDto> todas = todasDe(alumno, misGrupos);
        List<Vistas.TareaAlumnoDto> proximas = todas.stream()
                .filter(t -> t.estado().equals("PENDIENTE"))
                .sorted(Comparator.comparing(t -> Texto.leerFecha(t.fechaVence())))
                .limit(3).toList();
        double promedio = todas.stream().filter(t -> t.calificacion() != null)
                .mapToDouble(Vistas.TareaAlumnoDto::calificacion).average().orElse(0);
        return new ResumenDto(misGrupos.size(), contar(todas, "PENDIENTE"),
                contar(todas, "ENTREGADA"), contar(todas, "CALIFICADA"), promedio, proximas);
    }

    private static int contar(List<Vistas.TareaAlumnoDto> lista, String estado) {
        return (int) lista.stream().filter(t -> t.estado().equals(estado)).count();
    }

    private List<Vistas.TareaAlumnoDto> todasDe(Usuario a, List<Grupo> misGrupos) {
        List<Grupo> gs = misGrupos != null ? misGrupos : grupos.deAlumno(a);
        java.util.Map<Long, Entrega> suyas = entregasDe(a);
        return gs.stream().flatMap(g -> deGrupo(g, a, suyas).stream()).toList();
    }

    private java.util.Map<Long, Entrega> entregasDe(Usuario a) {
        java.util.Map<Long, Entrega> suyas = new java.util.HashMap<>();
        entregas.findByAlumnoId(a.id).forEach(e -> suyas.put(e.tareaId, e));
        return suyas;
    }

    private List<Vistas.TareaAlumnoDto> deGrupo(Grupo g, Usuario a, java.util.Map<Long, Entrega> suyas) {
        return vistas.paraAlumno(g, a, suyas);
    }

    private Tarea buscar(Long id) {
        return tareas.findById(id).orElseThrow(() -> ApiException.noEncontrado("la tarea"));
    }

    private Usuario alumno(String auth) {
        return acceso.exigir(auth, Rol.ESTUDIANTE);
    }
}
