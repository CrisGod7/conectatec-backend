package com.conectatec.api.chat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conectatec.api.archivos.Archivos;
import com.conectatec.api.archivos.VisorArchivos;
import com.conectatec.api.comun.ApiException;
import com.conectatec.api.comun.Texto;
import com.conectatec.api.grupos.Grupo;
import com.conectatec.api.grupos.Grupos;
import com.conectatec.api.usuarios.Rol;
import com.conectatec.api.usuarios.Usuario;
import com.conectatec.api.usuarios.UsuarioRepo;

@Service
class Chat implements VisorArchivos {

    record SalaDto(Long id, String nombre, String tipo, String avatarIniciales, String ultimoMensaje,
                   String fechaUltimo, int noLeidos, int miembros) {}
    record MensajeDto(Long id, String texto, String hora, boolean esMio, String autorNombre,
                      String autorIniciales, boolean tieneAdjunto, List<Archivos.ArchivoDto> archivos) {}

    private static final ZoneId ZONA = ZoneId.of("America/Mexico_City");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONA);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM").withZone(ZONA);

    private final SalaRepo salas;
    private final MensajeRepo mensajes;
    private final LecturaRepo lecturas;
    private final Grupos grupos;
    private final UsuarioRepo usuarios;
    private final Archivos archivos;

    Chat(SalaRepo salas, MensajeRepo mensajes, LecturaRepo lecturas, Grupos grupos, UsuarioRepo usuarios,
         Archivos archivos) {
        this.salas = salas;
        this.mensajes = mensajes;
        this.lecturas = lecturas;
        this.grupos = grupos;
        this.usuarios = usuarios;
        this.archivos = archivos;
    }

    /** Salas de grupo (creadas al primer uso) y privadas del usuario. */
    @Transactional
    List<SalaDto> salasDe(Usuario u) {
        List<Sala> lista = new ArrayList<>();
        List<Grupo> misGrupos = u.rol == Rol.DOCENTE ? grupos.deDocente(u) : grupos.deAlumno(u);
        for (Grupo g : misGrupos) {
            lista.add(salas.findByGrupoId(g.id).orElseGet(() -> {
                Sala s = new Sala();
                s.tipo = "GRUPO";
                s.grupoId = g.id;
                return salas.save(s);
            }));
        }
        lista.addAll(salas.findByTipoAndUsuarioAOrTipoAndUsuarioB("PRIVADO", u.id, "PRIVADO", u.id));
        return lista.stream().map(s -> dto(s, u)).toList();
    }

    SalaDto sala(Long id, Usuario u) {
        return dto(propia(id, u), u);
    }

    /** Sala privada entre un docente y un alumno que comparten grupo. */
    @Transactional
    SalaDto abrirPrivado(Usuario yo, Long otroId) {
        Usuario otro = usuarios.findById(otroId).orElseThrow(() -> ApiException.noEncontrado("el usuario"));
        Usuario docente = yo.rol == Rol.DOCENTE ? yo : otro;
        Usuario alumno = yo.rol == Rol.DOCENTE ? otro : yo;
        if (docente.rol != Rol.DOCENTE || alumno.rol != Rol.ESTUDIANTE
                || grupos.deDocente(docente).stream().noneMatch(g -> grupos.alumnos(g.id).stream()
                        .anyMatch(a -> a.id.equals(alumno.id)))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Solo puedes chatear con docentes o alumnos de tus grupos");
        }
        long a = Math.min(yo.id, otroId), b = Math.max(yo.id, otroId);
        Sala s = salas.findByUsuarioAAndUsuarioB(a, b).orElseGet(() -> {
            Sala nueva = new Sala();
            nueva.tipo = "PRIVADO";
            nueva.usuarioA = a;
            nueva.usuarioB = b;
            return salas.save(nueva);
        });
        return dto(s, yo);
    }

    /** Mensajes con id mayor a {@code despues}; los marca como leídos. */
    @Transactional
    List<MensajeDto> leer(Long salaId, long despues, Usuario u) {
        propia(salaId, u);
        List<Mensaje> nuevos = mensajes.findBySalaIdAndIdGreaterThanOrderById(salaId, despues);
        if (!nuevos.isEmpty()) {
            Lectura l = lecturas.findBySalaIdAndUsuarioId(salaId, u.id).orElseGet(() -> {
                Lectura nueva = new Lectura();
                nueva.salaId = salaId;
                nueva.usuarioId = u.id;
                return nueva;
            });
            l.ultimoId = Math.max(l.ultimoId, nuevos.get(nuevos.size() - 1).id);
            lecturas.save(l);
        }
        return nuevos.stream().map(m -> mensaje(m, u)).toList();
    }

    @Transactional
    MensajeDto enviar(Long salaId, String texto, List<Long> archivosIds, Usuario u) {
        propia(salaId, u);
        Mensaje m = new Mensaje();
        m.salaId = salaId;
        m.autorId = u.id;
        boolean conArchivo = archivosIds != null && !archivosIds.isEmpty();
        m.texto = (texto == null || texto.isBlank()) && conArchivo ? "📎" : Texto.obligatorio(texto, "el mensaje", 2000);
        m.creado = Instant.now();
        m = mensajes.save(m);
        if (conArchivo) archivos.vincular(archivosIds, "MENSAJE", m.id, u);
        return mensaje(m, u);
    }

    int noLeidos(Usuario u) {
        return salasDe(u).stream().mapToInt(SalaDto::noLeidos).sum();
    }

    @Override
    public boolean puedeVer(String tipo, Long refId, Usuario usuario) {
        if (!"MENSAJE".equals(tipo)) return false;
        return mensajes.findById(refId).map(m -> {
            try {
                propia(m.salaId, usuario);
                return true;
            } catch (ApiException e) {
                return false;
            }
        }).orElse(false);
    }

    /** 404 si la sala no existe o el usuario no pertenece a ella. */
    private Sala propia(Long id, Usuario u) {
        Sala s = salas.findById(id).orElseThrow(() -> ApiException.noEncontrado("la sala"));
        boolean miembro;
        if (s.tipo.equals("PRIVADO")) {
            miembro = u.id.equals(s.usuarioA) || u.id.equals(s.usuarioB);
        } else {
            miembro = (u.rol == Rol.DOCENTE ? grupos.deDocente(u) : grupos.deAlumno(u))
                    .stream().anyMatch(g -> g.id.equals(s.grupoId));
        }
        if (!miembro) throw ApiException.noEncontrado("la sala");
        return s;
    }

    private SalaDto dto(Sala s, Usuario u) {
        String nombre, ultimo = "", fecha = "";
        int miembros = 0;
        if (s.tipo.equals("GRUPO")) {
            Grupo g = grupos.porId(s.grupoId);
            nombre = g.nombre;
            miembros = grupos.alumnos(g.id).size() + 1;
        } else {
            Usuario otro = usuarios.findById(u.id.equals(s.usuarioA) ? s.usuarioB : s.usuarioA).orElseThrow();
            nombre = otro.nombreCompleto();
        }
        Mensaje m = mensajes.findFirstBySalaIdOrderByIdDesc(s.id).orElse(null);
        if (m != null) {
            ultimo = m.texto;
            fecha = LocalDate.ofInstant(m.creado, ZONA).equals(Texto.hoy()) ? HORA.format(m.creado) : DIA.format(m.creado);
        }
        long visto = lecturas.findBySalaIdAndUsuarioId(s.id, u.id).map(l -> l.ultimoId).orElse(0L);
        int noLeidos = (int) mensajes.countBySalaIdAndIdGreaterThanAndAutorIdNot(s.id, visto, u.id);
        return new SalaDto(s.id, nombre, s.tipo, Texto.iniciales(nombre), ultimo, fecha, noLeidos, miembros);
    }

    private MensajeDto mensaje(Mensaje m, Usuario yo) {
        boolean mio = m.autorId.equals(yo.id);
        Usuario autor = mio ? yo : usuarios.findById(m.autorId).orElseThrow();
        List<Archivos.ArchivoDto> adj = archivos.de("MENSAJE", m.id);
        return new MensajeDto(m.id, m.texto, HORA.format(m.creado), mio, mio ? null : autor.nombreCompleto(),
                mio ? null : Texto.iniciales(autor.nombreCompleto()), !adj.isEmpty(), adj);
    }
}
