package com.conectatec.api.tareas;

import org.springframework.stereotype.Component;

import com.conectatec.api.archivos.VisorArchivos;
import com.conectatec.api.grupos.Grupos;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;

/** Quién puede ver los archivos de una tarea (docente y alumnos del grupo) o de una entrega (su autor y el docente). */
@Component
class VisoresTareas implements VisorArchivos {

    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final Grupos grupos;

    VisoresTareas(TareaRepo tareas, EntregaRepo entregas, Grupos grupos) {
        this.tareas = tareas;
        this.entregas = entregas;
        this.grupos = grupos;
    }

    @Override
    public boolean puedeVer(String tipo, Long refId, Usuario u) {
        if (tipo.equals("TAREA")) {
            return tareas.findById(refId).map(t -> perteneceAlGrupo(t.grupoId, u)).orElse(false);
        }
        if (tipo.equals("ENTREGA")) {
            return entregas.findById(refId).map(e -> {
                if (e.alumnoId.equals(u.id)) return true;
                return u.rol == Rol.DOCENTE && tareas.findById(e.tareaId)
                        .map(t -> grupos.porId(t.grupoId).docenteId.equals(u.id)).orElse(false);
            }).orElse(false);
        }
        return false;
    }

    private boolean perteneceAlGrupo(Long grupoId, Usuario u) {
        if (u.rol == Rol.DOCENTE) return grupos.porId(grupoId).docenteId.equals(u.id);
        return u.rol == Rol.ESTUDIANTE && grupos.alumnos(grupoId).stream().anyMatch(a -> a.id.equals(u.id));
    }
}
