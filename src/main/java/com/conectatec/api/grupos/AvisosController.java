package com.conectatec.api.grupos;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.comun.Texto;
import com.conectatec.api.usuarios.Acceso;
import com.conectatec.api.usuarios.Rol;

@RestController
class AvisosController {

    record Nuevo(String texto) {}
    record AvisoDto(Long id, String texto, String fecha) {}

    private static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("America/Mexico_City"));

    private final AvisoRepo avisos;
    private final Grupos grupos;
    private final Acceso acceso;

    AvisosController(AvisoRepo avisos, Grupos grupos, Acceso acceso) {
        this.avisos = avisos;
        this.grupos = grupos;
        this.acceso = acceso;
    }

    @PostMapping("/api/docente/grupos/{id}/avisos")
    @ResponseStatus(HttpStatus.CREATED)
    AvisoDto publicar(@RequestHeader("Authorization") String auth, @PathVariable Long id, @RequestBody Nuevo n) {
        grupos.delDocente(id, acceso.exigir(auth, Rol.DOCENTE));
        Aviso a = new Aviso();
        a.grupoId = id;
        a.texto = Texto.obligatorio(n.texto(), "el aviso", 1000);
        a.creado = Instant.now();
        return dto(avisos.save(a));
    }

    @GetMapping("/api/docente/grupos/{id}/avisos")
    List<AvisoDto> delDocente(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        grupos.delDocente(id, acceso.exigir(auth, Rol.DOCENTE));
        return avisos.findByGrupoIdOrderByIdDesc(id).stream().map(AvisosController::dto).toList();
    }

    @GetMapping("/api/estudiante/grupos/{id}/avisos")
    List<AvisoDto> delAlumno(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        grupos.delAlumno(id, acceso.exigir(auth, Rol.ESTUDIANTE));
        return avisos.findByGrupoIdOrderByIdDesc(id).stream().map(AvisosController::dto).toList();
    }

    private static AvisoDto dto(Aviso a) {
        return new AvisoDto(a.id, a.texto, FORMATO.format(a.creado));
    }
}
