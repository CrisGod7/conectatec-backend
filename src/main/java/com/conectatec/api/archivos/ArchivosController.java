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
