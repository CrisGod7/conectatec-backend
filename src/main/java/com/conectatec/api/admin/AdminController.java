package com.conectatec.api.admin;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.archivos.Archivos;
import com.conectatec.api.chat.*;
import com.conectatec.api.comun.ApiException;
import com.conectatec.api.comun.Texto;
import com.conectatec.api.grupos.*;
import com.conectatec.api.tareas.*;
import com.conectatec.api.usuarios.*;

/**
 * Vista global para el administrador. Es el módulo de más arriba: lee de usuarios, grupos, tareas y chat.
 * Los nombres de campo coinciden con los de DatosPruebaAdmin de la app.
 */
@RestController
@RequestMapping("/api/admin")
class AdminController {

    record UsuarioDto(Long id, String nombre, String correo, String rol, boolean activo, String registro,
                      String registroTexto, String ultimoAcceso, boolean fotoVerificada, String matricula,
                      String carrera, int semestre) {}
    record GrupoDto(Long id, String nombre, String materia, Long docenteId, String codigo, String creado,
                    boolean activo, List<Long> alumnos, int avisos) {}
    record ActividadDto(Long id, String titulo, String tipo, String estado, String fecha, Long grupoId, String bloque,
                        String publicada, int calificadas, int entregadasSinCalificar, int calificacionMax) {}
    record AlumnoGrupoDto(Long alumnoId, Long grupoId, int entregadas, int total, int calificadas) {}
    record ResumenDto(List<UsuarioDto> usuarios, List<GrupoDto> grupos, List<ActividadDto> actividades,
                      int[] calificacionesPorRango, List<AlumnoGrupoDto> resumenes) {}
    record CambioGrupo(Boolean activo) {}

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final Locale ES = Locale.forLanguageTag("es-MX");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DIA_TEXTO = DateTimeFormatter.ofPattern("d MMM yyyy", ES);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("d MMM, HH:mm", ES);

    private final Acceso acceso;
    private final UsuarioRepo usuarios;
    private final SesionRepo sesiones;
    private final GrupoRepo grupos;
    private final InscripcionRepo inscripciones;
    private final AvisoRepo avisos;
    private final BloqueRepo bloques;
    private final TareaRepo tareas;
    private final EntregaRepo entregas;
    private final SalaRepo salas;
    private final MensajeRepo mensajes;
    private final LecturaRepo lecturas;
    private final Archivos archivos;

    AdminController(Acceso acceso, UsuarioRepo usuarios, SesionRepo sesiones, GrupoRepo grupos,
                    InscripcionRepo inscripciones, AvisoRepo avisos, BloqueRepo bloques, TareaRepo tareas,
                    EntregaRepo entregas, SalaRepo salas, MensajeRepo mensajes, LecturaRepo lecturas,
                    Archivos archivos) {
        this.archivos = archivos;
        this.acceso = acceso;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.grupos = grupos;
        this.inscripciones = inscripciones;
        this.avisos = avisos;
        this.bloques = bloques;
        this.tareas = tareas;
        this.entregas = entregas;
        this.salas = salas;
        this.mensajes = mensajes;
        this.lecturas = lecturas;
    }

    @GetMapping("/resumen")
    ResumenDto resumen(@RequestHeader("Authorization") String auth) {
        acceso.exigir(auth, Rol.ADMIN);
        List<Usuario> todos = usuarios.findAll();
        List<Inscripcion> insc = inscripciones.findAll();
        List<Entrega> ents = entregas.findAll();
        Map<Long, Bloque> bloquePorId = new HashMap<>();
        bloques.findAll().forEach(b -> bloquePorId.put(b.id, b));
        Map<Long, Integer> avisosPorGrupo = new HashMap<>();
        avisos.findAll().forEach(a -> avisosPorGrupo.merge(a.grupoId, 1, Integer::sum));
        Map<Long, List<Long>> alumnosPorGrupo = new HashMap<>();
        insc.forEach(i -> alumnosPorGrupo.computeIfAbsent(i.grupoId, k -> new ArrayList<>()).add(i.alumnoId));
        Map<Long, List<Entrega>> entregasPorTarea = new HashMap<>();
        ents.forEach(e -> entregasPorTarea.computeIfAbsent(e.tareaId, k -> new ArrayList<>()).add(e));
        LocalDate hoy = Texto.hoy();

        java.util.Set<Long> conFoto = archivos.conFoto();
        Map<Long, Instant> ultimaSesion = new HashMap<>();
        sesiones.findAll().forEach(x -> ultimaSesion.merge(x.usuarioId, x.expira.minus(Acceso.VIGENCIA_SESION),
                (p, q) -> p.isAfter(q) ? p : q));
        List<UsuarioDto> us = new ArrayList<>();
        for (Usuario u : todos) {
            Instant ultimo = ultimaSesion.get(u.id);
            us.add(new UsuarioDto(u.id, u.nombreCompleto(), u.correo, u.rol.name(), u.activo,
                    u.creado == null ? "—" : DIA.format(u.creado.atZone(ZONA)),
                    u.creado == null ? "—" : DIA_TEXTO.format(u.creado.atZone(ZONA)),
                    acceso(ultimo), conFoto.contains(u.id), u.numeroControl, "Sin registrar", 0));
        }

        List<Tarea> todasTareas = tareas.findAll();
        List<GrupoDto> gs = new ArrayList<>();
        for (Grupo g : grupos.findAll()) {
            gs.add(new GrupoDto(g.id, g.nombre, g.materia, g.docenteId, g.codigo, Texto.fecha(g.creado), g.activo,
                    alumnosPorGrupo.getOrDefault(g.id, List.of()), avisosPorGrupo.getOrDefault(g.id, 0)));
        }

        int[] rangos = new int[4];
        List<ActividadDto> as = new ArrayList<>();
        for (Tarea t : todasTareas) {
            List<Entrega> es = entregasPorTarea.getOrDefault(t.id, List.of());
            int calificadas = (int) es.stream().filter(e -> e.calificacion != null).count();
            int sinCalificar = es.size() - calificadas;
            for (Entrega e : es) {
                if (e.calificacion != null) rangos[e.calificacion < 60 ? 0 : e.calificacion < 80 ? 1 : e.calificacion < 90 ? 2 : 3]++;
            }
            int inscritos = alumnosPorGrupo.getOrDefault(t.grupoId, List.of()).size();
            String estado = inscritos > 0 && calificadas == inscritos ? "COMPLETADA"
                    : t.vence.isBefore(hoy) ? "VENCIDA" : "EN_CURSO";
            Bloque b = bloquePorId.get(t.bloqueId);
            as.add(new ActividadDto(t.id, t.titulo, t.tipo, estado, Texto.fecha(t.vence), t.grupoId,
                    b == null ? "—" : "Bloque " + b.numero + " · " + b.nombre, Texto.fecha(t.publicada),
                    calificadas, sinCalificar, 100));
        }

        List<AlumnoGrupoDto> rs = new ArrayList<>();
        for (Inscripcion i : insc) {
            int total = 0, entregadas = 0, calificadas = 0;
            for (Tarea t : todasTareas) {
                if (!t.grupoId.equals(i.grupoId)) continue;
                total++;
                for (Entrega e : entregasPorTarea.getOrDefault(t.id, List.of())) {
                    if (!e.alumnoId.equals(i.alumnoId)) continue;
                    entregadas++;
                    if (e.calificacion != null) calificadas++;
                }
            }
            rs.add(new AlumnoGrupoDto(i.alumnoId, i.grupoId, entregadas, total, calificadas));
        }
        return new ResumenDto(us, gs, as, rangos, rs);
    }

    @PatchMapping("/grupos/{id}")
    GrupoDto cambiarGrupo(@RequestHeader("Authorization") String auth, @PathVariable Long id, @RequestBody CambioGrupo c) {
        acceso.exigir(auth, Rol.ADMIN);
        Grupo g = grupos.findById(id).orElseThrow(() -> ApiException.noEncontrado("el grupo"));
        if (c.activo() != null) g.activo = c.activo();
        grupos.save(g);
        return new GrupoDto(g.id, g.nombre, g.materia, g.docenteId, g.codigo, Texto.fecha(g.creado), g.activo,
                List.of(), 0);
    }

    @DeleteMapping("/grupos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void eliminarGrupo(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        acceso.exigir(auth, Rol.ADMIN);
        grupos.findById(id).orElseThrow(() -> ApiException.noEncontrado("el grupo"));
        for (Tarea t : tareas.findByGrupoIdOrderByVence(id)) entregas.deleteByTareaId(t.id);
        tareas.deleteByGrupoId(id);
        bloques.deleteByGrupoId(id);
        avisos.deleteByGrupoId(id);
        inscripciones.deleteByGrupoId(id);
        salas.findByGrupoId(id).ifPresent(s -> borrarSala(s.id));
        grupos.deleteById(id);
    }

    /** Un docente con grupos no se elimina: primero hay que eliminar o desactivar sus grupos. */
    @DeleteMapping("/usuarios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void eliminarUsuario(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        Usuario admin = acceso.exigir(auth, Rol.ADMIN);
        if (admin.id.equals(id)) throw ApiException.invalido("No puedes eliminar tu propia cuenta");
        usuarios.findById(id).orElseThrow(() -> ApiException.noEncontrado("el usuario"));
        if (!grupos.findByDocenteIdOrderById(id).isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "Primero elimina los grupos de este docente");
        }
        usuarioSinFoto(id);
        sesiones.deleteByUsuarioId(id);
        acceso.invalidar();
        inscripciones.deleteByAlumnoId(id);
        entregas.deleteByAlumnoId(id);
        lecturas.deleteByUsuarioId(id);
        for (Sala s : salas.findByUsuarioAOrUsuarioB(id, id)) borrarSala(s.id);
        mensajes.deleteByAutorId(id);
        usuarios.deleteById(id);
        acceso.invalidar();
    }

    private void usuarioSinFoto(Long id) {
        usuarios.findById(id).ifPresent(archivos::quitarFoto);
    }

    private void borrarSala(Long salaId) {
        mensajes.deleteBySalaId(salaId);
        lecturas.deleteBySalaId(salaId);
        salas.deleteById(salaId);
    }

    private static String acceso(Instant ultimo) {
        if (ultimo == null) return "—";
        var f = ultimo.atZone(ZONA);
        LocalDate dia = f.toLocalDate();
        if (dia.equals(Texto.hoy())) return "Hoy, " + HORA.format(f);
        if (dia.equals(Texto.hoy().minusDays(1))) return "Ayer, " + HORA.format(f);
        return DIA_HORA.format(f);
    }
}
