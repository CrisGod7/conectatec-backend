package com.conectatec.api.tareas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
@RequestMapping("/api/docente")
class TareasDocenteController {

    record NuevoBloque(String nombre) {}
    record NuevaTarea(String titulo, String tipo, String descripcion, String fechaVence, List<Long> archivos) {}
    record Calificacion(Integer calificacion, String retroalimentacion) {}
    record BloqueDto(Long id, int numero, String nombre, int totalTareas, int enCurso) {}
    record PendienteDto(Vistas.EntregaDto entrega, Vistas.TareaDto tarea, String nombreGrupo) {}
    record ResumenDto(int gruposActivos, int alumnosTotales, int tareasEnCurso, int porCalificar,
                      int[] tareasPorTipo, int[] entregasPorEstado, int[] calificacionesPorRango) {}

    private static final List<String> TIPOS = List.of("TAREA", "TRABAJO", "EXAMEN", "PROYECTO");

    private final BloqueRepo bloques;
    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final Grupos grupos;
    private final Vistas vistas;
    private final Archivos archivos;
    private final Acceso acceso;

    TareasDocenteController(BloqueRepo bloques, TareaRepo tareas, EntregaRepo entregas,
                            Grupos grupos, Vistas vistas, Archivos archivos, Acceso acceso) {
        this.archivos = archivos;
        this.bloques = bloques;
        this.tareas = tareas;
        this.entregas = entregas;
        this.grupos = grupos;
        this.vistas = vistas;
        this.acceso = acceso;
    }

    @GetMapping("/grupos/{grupoId}/bloques")
    List<BloqueDto> bloques(@RequestHeader("Authorization") String auth, @PathVariable Long grupoId) {
        grupos.delDocente(grupoId, docente(auth));
        List<Vistas.TareaDto> todas = tareas.findByGrupoIdOrderByVence(grupoId).stream().map(vistas::tarea).toList();
        return bloques.findByGrupoIdOrderByNumero(grupoId).stream().map(b -> {
            List<Vistas.TareaDto> suyas = todas.stream().filter(t -> t.bloqueId().equals(b.id)).toList();
            int enCurso = (int) suyas.stream().filter(t -> t.estado().equals("EN_CURSO")).count();
            return new BloqueDto(b.id, b.numero, b.nombre, suyas.size(), enCurso);
        }).toList();
    }

    @PostMapping("/grupos/{grupoId}/bloques")
    @ResponseStatus(HttpStatus.CREATED)
    BloqueDto crearBloque(@RequestHeader("Authorization") String auth, @PathVariable Long grupoId,
                          @RequestBody NuevoBloque n) {
        grupos.delDocente(grupoId, docente(auth));
        Bloque b = new Bloque();
        b.grupoId = grupoId;
        b.nombre = Texto.obligatorio(n.nombre(), "nombre", 100);
        b.numero = bloques.findByGrupoIdOrderByNumero(grupoId).stream().mapToInt(x -> x.numero).max().orElse(0) + 1;
        b = bloques.save(b);
        return new BloqueDto(b.id, b.numero, b.nombre, 0, 0);
    }

    @GetMapping("/grupos/{grupoId}/bloques/{bloqueId}/tareas")
    List<Vistas.TareaDto> tareas(@RequestHeader("Authorization") String auth, @PathVariable Long grupoId,
                                 @PathVariable Long bloqueId) {
        grupos.delDocente(grupoId, docente(auth));
        return tareas.findByGrupoIdOrderByVence(grupoId).stream()
                .filter(t -> t.bloqueId.equals(bloqueId)).map(vistas::tarea).toList();
    }

    @PostMapping("/grupos/{grupoId}/bloques/{bloqueId}/tareas")
    @ResponseStatus(HttpStatus.CREATED)
    Vistas.TareaDto publicar(@RequestHeader("Authorization") String auth, @PathVariable Long grupoId,
                             @PathVariable Long bloqueId, @RequestBody NuevaTarea n) {
        Usuario docente = docente(auth);
        grupos.delDocente(grupoId, docente);
        bloques.findById(bloqueId).filter(b -> b.grupoId.equals(grupoId))
                .orElseThrow(() -> ApiException.noEncontrado("el bloque"));
        Tarea t = new Tarea();
        t.grupoId = grupoId;
        t.bloqueId = bloqueId;
        t.titulo = Texto.obligatorio(n.titulo(), "título", 150);
        if (!TIPOS.contains(n.tipo())) throw ApiException.invalido("Tipo de tarea no válido");
        t.tipo = n.tipo();
        t.descripcion = n.descripcion() == null || n.descripcion().isBlank()
                ? "" : Texto.obligatorio(n.descripcion(), "descripción", 2000);
        t.publicada = Texto.hoy();
        t.vence = Texto.leerFecha(n.fechaVence());
        t = tareas.save(t);
        archivos.vincular(n.archivos(), "TAREA", t.id, docente);
        return vistas.tarea(t);
    }

    @GetMapping("/tareas/{tareaId}")
    Vistas.TareaDto tarea(@RequestHeader("Authorization") String auth, @PathVariable Long tareaId) {
        return vistas.tarea(propia(tareaId, docente(auth)));
    }

    @GetMapping("/tareas/{tareaId}/entregas")
    List<Vistas.EntregaDto> entregas(@RequestHeader("Authorization") String auth, @PathVariable Long tareaId) {
        return vistas.entregas(propia(tareaId, docente(auth)));
    }

    @PutMapping("/tareas/{tareaId}/entregas/{alumnoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void calificar(@RequestHeader("Authorization") String auth, @PathVariable Long tareaId,
                   @PathVariable Long alumnoId, @RequestBody Calificacion c) {
        Tarea t = propia(tareaId, docente(auth));
        if (c.calificacion() == null || c.calificacion() < 0 || c.calificacion() > 100) {
            throw ApiException.invalido("La calificación va de 0 a 100");
        }
        if (grupos.alumnos(t.grupoId).stream().noneMatch(a -> a.id.equals(alumnoId))) {
            throw ApiException.noEncontrado("el alumno en este grupo");
        }
        Entrega e = entregas.findByTareaIdAndAlumnoId(tareaId, alumnoId).orElseGet(() -> {
            Entrega nueva = new Entrega();
            nueva.tareaId = tareaId;
            nueva.alumnoId = alumnoId;
            nueva.fecha = Texto.hoy();
            return nueva;
        });
        e.actualizado = java.time.Instant.now();
        e.calificacion = c.calificacion();
        e.retroalimentacion = c.retroalimentacion() == null || c.retroalimentacion().isBlank()
                ? null : Texto.obligatorio(c.retroalimentacion(), "retroalimentación", 1000);
        entregas.save(e);
    }

    record AlumnoDto(Long id, String nombre, String iniciales, String correo, String matricula, String semestre,
                     String carrera, String fechaInscripcion, int totalActividades, int entregadas,
                     int calificadas, int pendientes) {}

    /** Solo alumnos inscritos en algún grupo del docente. */
    @GetMapping("/alumnos/{alumnoId}")
    AlumnoDto alumno(@RequestHeader("Authorization") String auth, @PathVariable Long alumnoId) {
        Usuario alumno = null;
        int total = 0, entregadas = 0, calificadas = 0;
        for (Grupo g : grupos.deDocente(docente(auth))) {
            Usuario enGrupo = grupos.alumnos(g.id).stream().filter(a -> a.id.equals(alumnoId)).findFirst().orElse(null);
            if (enGrupo == null) continue;
            alumno = enGrupo;
            Map<Long, Entrega> suyas = new java.util.HashMap<>();
            entregas.findByAlumnoId(alumnoId).forEach(x -> suyas.put(x.tareaId, x));
            for (Tarea t : tareas.findByGrupoIdOrderByVence(g.id)) {
                total++;
                Entrega e = suyas.get(t.id);
                if (e != null) entregadas++;
                if (e != null && e.calificacion != null) calificadas++;
            }
        }
        if (alumno == null) throw ApiException.noEncontrado("el alumno en tus grupos");
        String nombre = alumno.nombreCompleto();
        return new AlumnoDto(alumno.id, nombre, Texto.iniciales(nombre), alumno.correo, alumno.numeroControl,
                "Sin registrar", "Sin registrar", "Sin registrar", total, entregadas, calificadas, total - entregadas);
    }

    @GetMapping("/por-calificar")
    List<PendienteDto> porCalificar(@RequestHeader("Authorization") String auth) {
        List<PendienteDto> lista = new ArrayList<>();
        for (Grupo g : grupos.deDocente(docente(auth))) {
            List<Usuario> delGrupo = grupos.alumnos(g.id);
            for (Tarea t : tareas.findByGrupoIdOrderByVence(g.id)) {
                List<Vistas.EntregaDto> filas = vistas.entregas(t, delGrupo, true);
                Vistas.TareaDto dto = vistas.tarea(t, filas);
                for (Vistas.EntregaDto e : filas) {
                    if (e.estado() == Vistas.ENTREGADA) lista.add(new PendienteDto(e, dto, g.nombre));
                }
            }
        }
        return lista;
    }

    @GetMapping("/resumen")
    ResumenDto resumen(@RequestHeader("Authorization") String auth) {
        List<Grupo> mios = grupos.deDocente(docente(auth));
        int enCurso = 0, porCalificar = 0;
        int[] porTipo = new int[4], porEstado = new int[3], rangos = new int[4];
        Set<Long> alumnos = new java.util.HashSet<>();
        for (Grupo g : mios) {
            List<Usuario> delGrupo = grupos.alumnos(g.id);
            delGrupo.forEach(a -> alumnos.add(a.id));
            for (Tarea t : tareas.findByGrupoIdOrderByVence(g.id)) {
                porTipo[TIPOS.indexOf(t.tipo)]++;
                List<Vistas.EntregaDto> filas = vistas.entregas(t, delGrupo, false);
                if (vistas.tarea(t, filas).estado().equals("EN_CURSO")) enCurso++;
                for (Vistas.EntregaDto e : filas) {
                    if (e.estado() == Vistas.CALIFICADA) {
                        porEstado[0]++;
                        int c = e.calificacion();
                        rangos[c < 60 ? 0 : c < 80 ? 1 : c < 90 ? 2 : 3]++;
                    } else if (e.estado() == Vistas.ENTREGADA) {
                        porEstado[1]++;
                        porCalificar++;
                    } else {
                        porEstado[2]++;
                    }
                }
            }
        }
        return new ResumenDto((int) mios.stream().filter(g -> g.activo).count(), alumnos.size(), enCurso,
                porCalificar, porTipo, porEstado, rangos);
    }

    private Usuario docente(String auth) {
        return acceso.exigir(auth, Rol.DOCENTE);
    }

    private Tarea propia(Long tareaId, Usuario docente) {
        Tarea t = tareas.findById(tareaId).orElseThrow(() -> ApiException.noEncontrado("la tarea"));
        grupos.delDocente(t.grupoId, docente);
        return t;
    }
}
