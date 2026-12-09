package com.conectatec.api.tareas;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.conectatec.api.archivos.Archivos;
import com.conectatec.api.archivos.Archivos.ArchivoDto;
import com.conectatec.api.comun.Texto;
import com.conectatec.api.grupos.Grupo;
import com.conectatec.api.grupos.Grupos;
import com.conectatec.api.grupos.ResumenTareas;
import com.conectatec.api.usuarios.Usuario;

/** Arma las respuestas con los mismos nombres de campo que los modelos de la app. */
@Service
class Vistas implements ResumenTareas {

    // Códigos de estado de Entrega en la app
    static final int ENTREGADA = 1, CALIFICADA = 2, SIN_ENTREGAR = 3;

    record TareaDto(Long id, String titulo, String tipo, String estado, Long grupoId, Long bloqueId,
                    String fechaPublicacion, String fechaVence, int totalAlumnos, int entregadas) {}
    record EntregaDto(Long alumnoId, String alumnoNombre, String alumnoIniciales, int estado,
                      String fechaEntrega, Integer calificacion, String comentario, List<ArchivoDto> archivos) {}
    record TareaAlumnoDto(Long id, String titulo, String tipo, String estado, Long grupoId, String nombreGrupo,
                          String materia, String docente, Long bloqueId, String nombreBloque, String fechaVence,
                          Double calificacion, String retroalimentacion, String descripcion,
                          List<ArchivoDto> archivos, List<ArchivoDto> misArchivos) {}

    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final BloqueRepo bloques;
    private final Grupos grupos;
    private final Archivos archivos;

    Vistas(TareaRepo tareas, EntregaRepo entregas, BloqueRepo bloques, Grupos grupos, Archivos archivos) {
        this.archivos = archivos;
        this.tareas = tareas;
        this.entregas = entregas;
        this.bloques = bloques;
        this.grupos = grupos;
    }

    TareaDto tarea(Tarea t) {
        return tarea(t, entregas(t, false));
    }

    /** Para quien ya tiene las entregas de la tarea y no quiere volver a pedirlas. */
    TareaDto tarea(Tarea t, List<EntregaDto> lista) {
        int entregadas = (int) lista.stream().filter(e -> e.estado() != SIN_ENTREGAR).count();
        boolean todoCalificado = !lista.isEmpty() && lista.stream().allMatch(e -> e.estado() == CALIFICADA);
        String estado = todoCalificado ? "COMPLETADA" : t.vence.isBefore(Texto.hoy()) ? "VENCIDA" : "EN_CURSO";
        return new TareaDto(t.id, t.titulo, t.tipo, estado, t.grupoId, t.bloqueId,
                Texto.fecha(t.publicada), Texto.fecha(t.vence), lista.size(), entregadas);
    }

    /** Una fila por alumno inscrito, haya entregado o no. */
    List<EntregaDto> entregas(Tarea t) {
        return entregas(t, true);
    }

    /** Dos consultas por tarea, sin importar cuántos alumnos haya. Sin archivos es más barato. */
    List<EntregaDto> entregas(Tarea t, boolean conArchivos) {
        return entregas(t, grupos.alumnos(t.grupoId), conArchivos);
    }

    /** Igual, para quien ya cargó los alumnos del grupo y los reutiliza en todas sus tareas. */
    List<EntregaDto> entregas(Tarea t, List<Usuario> alumnosDelGrupo, boolean conArchivos) {
        Map<Long, Entrega> porAlumno = new HashMap<>();
        entregas.findByTareaId(t.id).forEach(e -> porAlumno.put(e.alumnoId, e));
        return alumnosDelGrupo.stream()
                .map(a -> entrega(a, porAlumno.get(a.id), conArchivos))
                .toList();
    }

    EntregaDto entrega(Usuario a, Entrega e) {
        return entrega(a, e, true);
    }

    private EntregaDto entrega(Usuario a, Entrega e, boolean conArchivos) {
        String nombre = a.nombreCompleto();
        if (e == null) {
            return new EntregaDto(a.id, nombre, Texto.iniciales(nombre), SIN_ENTREGAR, null, null, null, List.of());
        }
        return new EntregaDto(a.id, nombre, Texto.iniciales(nombre),
                e.calificacion == null ? ENTREGADA : CALIFICADA,
                Texto.fecha(e.fecha), e.calificacion, e.comentario,
                conArchivos ? archivos.de("ENTREGA", e.id) : List.of());
    }

    TareaAlumnoDto paraAlumno(Tarea t, Grupo g, Usuario alumno) {
        Map<Long, String> nombres = new HashMap<>();
        bloques.findById(t.bloqueId).ifPresent(b -> nombres.put(b.id, b.nombre));
        return paraAlumno(t, g, alumno, grupos.docente(g).nombreCompleto(), nombres,
                entregas.findByTareaIdAndAlumnoId(t.id, alumno.id).orElse(null));
    }

    /** Todas las tareas de un grupo para el alumno; docente, bloques y entregas se piden una sola vez. */
    List<TareaAlumnoDto> paraAlumno(Grupo g, Usuario alumno, Map<Long, Entrega> entregasDelAlumno) {
        String docente = grupos.docente(g).nombreCompleto();
        Map<Long, String> nombres = new HashMap<>();
        bloques.findByGrupoIdOrderByNumero(g.id).forEach(b -> nombres.put(b.id, b.nombre));
        return tareas.findByGrupoIdOrderByVence(g.id).stream()
                .map(t -> paraAlumno(t, g, alumno, docente, nombres, entregasDelAlumno.get(t.id))).toList();
    }

    private TareaAlumnoDto paraAlumno(Tarea t, Grupo g, Usuario alumno, String docente,
                                      Map<Long, String> nombresBloque, Entrega e) {
        String estado = e != null ? (e.calificacion != null ? "CALIFICADA" : "ENTREGADA")
                : t.vence.isBefore(Texto.hoy()) ? "VENCIDA" : "PENDIENTE";
        return new TareaAlumnoDto(t.id, t.titulo, t.tipo, estado, g.id, g.nombre, g.materia,
                docente, t.bloqueId,
                nombresBloque.getOrDefault(t.bloqueId, ""), Texto.fecha(t.vence),
                e == null || e.calificacion == null ? null : e.calificacion.doubleValue(),
                e == null ? null : e.retroalimentacion, t.descripcion,
                archivos.de("TAREA", t.id), e == null ? List.of() : archivos.de("ENTREGA", e.id));
    }

    @Override
    public int totalTareas(Long grupoId) {
        return tareas.findByGrupoIdOrderByVence(grupoId).size();
    }

    @Override
    public int porCalificar(Long grupoId) {
        List<Long> ids = tareas.findByGrupoIdOrderByVence(grupoId).stream().map(t -> t.id).toList();
        return ids.isEmpty() ? 0 : (int) entregas.countByTareaIdInAndCalificacionIsNull(ids);
    }
}
