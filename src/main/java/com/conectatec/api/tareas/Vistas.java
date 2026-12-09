package com.conectatec.api.tareas;

import java.util.List;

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
        List<EntregaDto> lista = entregas(t);
        int entregadas = (int) lista.stream().filter(e -> e.estado() != SIN_ENTREGAR).count();
        boolean todoCalificado = !lista.isEmpty() && lista.stream().allMatch(e -> e.estado() == CALIFICADA);
        String estado = todoCalificado ? "COMPLETADA" : t.vence.isBefore(Texto.hoy()) ? "VENCIDA" : "EN_CURSO";
        return new TareaDto(t.id, t.titulo, t.tipo, estado, t.grupoId, t.bloqueId,
                Texto.fecha(t.publicada), Texto.fecha(t.vence), lista.size(), entregadas);
    }

    /** Una fila por alumno inscrito, haya entregado o no. */
    List<EntregaDto> entregas(Tarea t) {
        return grupos.alumnos(t.grupoId).stream()
                .map(a -> entrega(a, entregas.findByTareaIdAndAlumnoId(t.id, a.id).orElse(null)))
                .toList();
    }

    EntregaDto entrega(Usuario a, Entrega e) {
        String nombre = a.nombreCompleto();
        if (e == null) {
            return new EntregaDto(a.id, nombre, Texto.iniciales(nombre), SIN_ENTREGAR, null, null, null, List.of());
        }
        return new EntregaDto(a.id, nombre, Texto.iniciales(nombre),
                e.calificacion == null ? ENTREGADA : CALIFICADA,
                Texto.fecha(e.fecha), e.calificacion, e.comentario, archivos.de("ENTREGA", e.id));
    }

    TareaAlumnoDto paraAlumno(Tarea t, Grupo g, Usuario alumno) {
        Entrega e = entregas.findByTareaIdAndAlumnoId(t.id, alumno.id).orElse(null);
        String estado = e != null ? (e.calificacion != null ? "CALIFICADA" : "ENTREGADA")
                : t.vence.isBefore(Texto.hoy()) ? "VENCIDA" : "PENDIENTE";
        return new TareaAlumnoDto(t.id, t.titulo, t.tipo, estado, g.id, g.nombre, g.materia,
                grupos.docente(g).nombreCompleto(), t.bloqueId,
                bloques.findById(t.bloqueId).map(b -> b.nombre).orElse(""), Texto.fecha(t.vence),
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
        return (int) tareas.findByGrupoIdOrderByVence(grupoId).stream()
                .flatMap(t -> entregas(t).stream())
                .filter(e -> e.estado() == ENTREGADA)
                .count();
    }
}
