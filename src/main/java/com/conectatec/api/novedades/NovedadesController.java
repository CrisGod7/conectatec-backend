package com.conectatec.api.novedades;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.conectatec.api.chat.Mensaje;
import com.conectatec.api.chat.MensajeRepo;
import com.conectatec.api.chat.Sala;
import com.conectatec.api.chat.SalaRepo;
import com.conectatec.api.grupos.Grupo;
import com.conectatec.api.grupos.Grupos;
import com.conectatec.api.grupos.AvisoRepo;
import com.conectatec.api.tareas.Entrega;
import com.conectatec.api.tareas.EntregaRepo;
import com.conectatec.api.tareas.Tarea;
import com.conectatec.api.tareas.TareaRepo;
import com.conectatec.api.usuarios.Acceso;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;
import com.conectatec.api.usuarios.UsuarioRepo;

/**
 * Lo nuevo para el usuario desde un instante: mensajes, avisos, entregas y calificaciones.
 * La app lo consulta en segundo plano y lo muestra como notificación local.
 * Es el módulo de más arriba: lee de chat, grupos y tareas.
 */
@RestController
@RequestMapping("/api/novedades")
class NovedadesController {

    record Novedad(String id, String tipo, String titulo, String texto) {}
    record Respuesta(long ahora, List<Novedad> novedades) {}

    private final Acceso acceso;
    private final Grupos grupos;
    private final SalaRepo salas;
    private final MensajeRepo mensajes;
    private final AvisoRepo avisos;
    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final UsuarioRepo usuarios;

    NovedadesController(Acceso acceso, Grupos grupos, SalaRepo salas, MensajeRepo mensajes, AvisoRepo avisos,
                        TareaRepo tareas, EntregaRepo entregas, UsuarioRepo usuarios) {
        this.acceso = acceso;
        this.grupos = grupos;
        this.salas = salas;
        this.mensajes = mensajes;
        this.avisos = avisos;
        this.tareas = tareas;
        this.entregas = entregas;
        this.usuarios = usuarios;
    }

    /** {@code desde}: milisegundos devueltos como {@code ahora} en la consulta anterior. */
    @GetMapping
    Respuesta novedades(@RequestHeader("Authorization") String auth, @RequestParam long desde) {
        Usuario u = acceso.exigir(auth);
        Instant ahora = Instant.now();
        // Máximo una hora hacia atrás, para no inundar tras días sin abrir la app
        Instant corte = Instant.ofEpochMilli(Math.max(desde, ahora.minusSeconds(3600).toEpochMilli()));
        boolean docente = u.rol == Rol.DOCENTE;
        List<Grupo> misGrupos = docente ? grupos.deDocente(u) : grupos.deAlumno(u);
        List<Novedad> lista = new ArrayList<>();

        // Chat: un aviso por sala con lo último que llegó
        List<Sala> misSalas = new ArrayList<>();
        for (Grupo g : misGrupos) salas.findByGrupoId(g.id).ifPresent(misSalas::add);
        misSalas.addAll(salas.findByTipoAndUsuarioAOrTipoAndUsuarioB("PRIVADO", u.id, "PRIVADO", u.id));
        for (Sala s : misSalas) {
            List<Mensaje> nuevos = mensajes.findBySalaIdAndCreadoAfterAndAutorIdNotOrderById(s.id, corte, u.id);
            if (nuevos.isEmpty()) continue;
            Mensaje ultimo = nuevos.get(nuevos.size() - 1);
            String autor = usuarios.findById(ultimo.autorId).map(Usuario::nombreCompleto).orElse("Alguien");
            String donde = s.tipo.equals("GRUPO") ? grupos.porId(s.grupoId).nombre : autor;
            String titulo = nuevos.size() == 1 ? "Mensaje de " + autor : nuevos.size() + " mensajes nuevos";
            lista.add(new Novedad("m" + ultimo.id, "CHAT", titulo + " · " + donde, ultimo.texto));
        }

        for (Grupo g : misGrupos) {
            // Avisos (los publica el docente: solo los reciben los alumnos)
            if (!docente) {
                avisos.findByGrupoIdAndCreadoAfterOrderById(g.id, corte).forEach(a ->
                        lista.add(new Novedad("a" + a.id, "AVISO", "Aviso en " + g.nombre, a.texto)));
            }
            for (Tarea t : tareas.findByGrupoIdOrderByVence(g.id)) {
                if (docente) {
                    for (Entrega e : entregas.findByTareaId(t.id)) {
                        if (e.calificacion == null && e.actualizado != null && e.actualizado.isAfter(corte)) {
                            String alumno = usuarios.findById(e.alumnoId).map(Usuario::nombreCompleto).orElse("Un alumno");
                            lista.add(new Novedad("e" + e.id + "-" + e.actualizado.toEpochMilli(), "ENTREGA",
                                    alumno + " entregó", t.titulo + " · " + g.nombre));
                        }
                    }
                } else {
                    entregas.findByTareaIdAndAlumnoId(t.id, u.id)
                            .filter(e -> e.calificacion != null && e.actualizado != null && e.actualizado.isAfter(corte))
                            .ifPresent(e -> lista.add(new Novedad("c" + e.id + "-" + e.actualizado.toEpochMilli(),
                                    "CALIFICACION", "Calificaron tu tarea", t.titulo + ": " + e.calificacion + "/100")));
                }
            }
        }
        return new Respuesta(ahora.toEpochMilli(), lista);
    }
}
