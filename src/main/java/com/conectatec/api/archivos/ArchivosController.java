package com.conectatec.api.archivos;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.usuarios.Acceso;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/archivos")
class ArchivosController {

    private final Archivos archivos;
    private final Acceso acceso;

    ArchivosController(Archivos archivos, Acceso acceso) {
        this.archivos = archivos;
        this.acceso = acceso;
    }

    /** Cuerpo = bytes del archivo; el nombre va en la URL. Máximo 4 MB. */
    @PostMapping(consumes = MediaType.ALL_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Archivos.ArchivoDto subir(@RequestHeader("Authorization") String auth, @RequestParam String nombre,
                              @RequestBody byte[] bytes) {
        return archivos.subir(acceso.exigir(auth), nombre, bytes);
    }

    record FotoDto(Long archivoId) {}
    record NuevaFoto(Long archivoId) {}

    /** Foto de perfil propia: {archivoId: null} si no tiene. */
    @GetMapping("/foto-perfil")
    FotoDto miFoto(@RequestHeader("Authorization") String auth) {
        Archivos.ArchivoDto f = archivos.foto(acceso.exigir(auth));
        return new FotoDto(f == null ? null : f.id());
    }

    /** Usa un archivo ya subido (JPG o PNG) como foto de perfil; la anterior se borra. */
    @PutMapping("/foto-perfil")
    FotoDto cambiarFoto(@RequestHeader("Authorization") String auth, @RequestBody NuevaFoto nueva) {
        if (nueva == null || nueva.archivoId() == null) throw com.conectatec.api.comun.ApiException.invalido("Falta la foto");
        return new FotoDto(archivos.fijarFoto(acceso.exigir(auth), nueva.archivoId()).id());
    }

    @DeleteMapping("/foto-perfil")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void quitarFoto(@RequestHeader("Authorization") String auth) {
        archivos.quitarFoto(acceso.exigir(auth));
    }

    /** Foto de perfil de otro usuario (imagen). 404 si no tiene o no se puede ver. */
    @GetMapping("/foto-perfil/{usuarioId}")
    ResponseEntity<byte[]> fotoDe(@RequestHeader("Authorization") String auth, @PathVariable Long usuarioId) {
        Archivo a = archivos.fotoVisible(usuarioId, acceso.exigir(auth));
        return ResponseEntity.ok()
                .contentType("png".equals(a.extension) ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .header("ETag", "\"" + a.id + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(archivos.bytes(a.id));
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> descargar(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        Archivo a = archivos.paraDescargar(id, acceso.exigir(auth));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(a.nombre, StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(archivos.bytes(id));
    }
}
