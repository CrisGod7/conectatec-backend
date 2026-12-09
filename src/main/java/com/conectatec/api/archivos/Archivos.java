package com.conectatec.api.archivos;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conectatec.api.comun.ApiException;
import com.conectatec.api.usuarios.Usuario;

@Service
public class Archivos {

    public static final int MAXIMO_POR_ENVIO = 5;
    static final String TIPO_FOTO = "FOTO";
    static final long PESO_MAXIMO = 4L * 1024 * 1024;
    private static final List<String> EXTENSIONES = List.of("pdf", "docx", "xlsx", "pptx", "jpg", "jpeg", "png", "zip");

    public record ArchivoDto(Long id, String nombre, String extension, long peso, boolean imagen) {}

    private final ArchivoRepo archivos;
    private final ArchivoDatosRepo datos;
    private final AdjuntoRepo adjuntos;
    private final ObjectProvider<VisorArchivos> visores;

    Archivos(ArchivoRepo archivos, ArchivoDatosRepo datos, AdjuntoRepo adjuntos, ObjectProvider<VisorArchivos> visores) {
        this.archivos = archivos;
        this.datos = datos;
        this.adjuntos = adjuntos;
        this.visores = visores;
    }

    @Transactional
    ArchivoDto subir(Usuario dueno, String nombre, byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw ApiException.invalido("El archivo está vacío");
        if (bytes.length > PESO_MAXIMO) throw ApiException.invalido("El archivo supera 4 MB");
        String limpio = nombre == null ? "" : nombre.replaceAll("[\\\\/\\r\\n\"]", "_").trim();
        if (limpio.isEmpty() || limpio.length() > 150) throw ApiException.invalido("Nombre de archivo no válido");
        String ext = limpio.contains(".") ? limpio.substring(limpio.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!EXTENSIONES.contains(ext)) throw ApiException.invalido("Formato no permitido");
        Archivo a = new Archivo();
        a.nombre = limpio;
        a.extension = ext;
        a.peso = bytes.length;
        a.duenoId = dueno.id;
        a.creado = Instant.now();
        a = archivos.save(a);
        ArchivoDatos d = new ArchivoDatos();
        d.archivoId = a.id;
        d.datos = bytes;
        datos.save(d);
        return dto(a);
    }

    /** Vincula archivos subidos por el mismo usuario; sustituye los vínculos anteriores. */
    @Transactional
    public void vincular(List<Long> ids, String tipo, Long refId, Usuario usuario) {
        List<Long> lista = ids == null ? List.of() : ids.stream().distinct().toList();
        if (lista.size() > MAXIMO_POR_ENVIO) throw ApiException.invalido("Máximo " + MAXIMO_POR_ENVIO + " archivos");
        for (Long id : lista) {
            Archivo a = archivos.findById(id).filter(x -> x.duenoId.equals(usuario.id))
                    .orElseThrow(() -> ApiException.noEncontrado("el archivo " + id));
            if (!adjuntos.findByArchivoId(a.id).isEmpty()) {
                throw ApiException.invalido("El archivo " + id + " ya se usó");
            }
        }
        adjuntos.deleteByTipoAndRefId(tipo, refId);
        for (Long id : lista) {
            Adjunto j = new Adjunto();
            j.archivoId = id;
            j.tipo = tipo;
            j.refId = refId;
            adjuntos.save(j);
        }
    }

    public List<ArchivoDto> de(String tipo, Long refId) {
        List<Long> ids = adjuntos.findByTipoAndRefId(tipo, refId).stream().map(j -> j.archivoId).toList();
        if (ids.isEmpty()) return List.of();
        java.util.Map<Long, Archivo> porId = new java.util.HashMap<>();
        archivos.findAllById(ids).forEach(a -> porId.put(a.id, a));
        return ids.stream().map(porId::get).filter(java.util.Objects::nonNull).map(Archivos::dto).toList();
    }

    /** Foto de perfil del usuario, si tiene. Solo imágenes subidas por él mismo. */
    @Transactional
    public ArchivoDto fijarFoto(Usuario usuario, Long archivoId) {
        Archivo a = archivos.findById(archivoId).filter(x -> x.duenoId.equals(usuario.id))
                .orElseThrow(() -> ApiException.noEncontrado("el archivo"));
        if (!dto(a).imagen()) throw ApiException.invalido("La foto debe ser JPG o PNG");
        List<Long> anteriores = adjuntos.findByTipoAndRefId(TIPO_FOTO, usuario.id).stream()
                .map(j -> j.archivoId).filter(id -> !id.equals(archivoId)).toList();
        adjuntos.deleteByTipoAndRefId(TIPO_FOTO, usuario.id);
        Adjunto j = new Adjunto();
        j.archivoId = archivoId;
        j.tipo = TIPO_FOTO;
        j.refId = usuario.id;
        adjuntos.save(j);
        anteriores.forEach(this::borrar);
        return dto(a);
    }

    public ArchivoDto foto(Usuario usuario) {
        return de(TIPO_FOTO, usuario.id).stream().findFirst().orElse(null);
    }

    @Transactional
    public void quitarFoto(Usuario usuario) {
        List<Long> ids = adjuntos.findByTipoAndRefId(TIPO_FOTO, usuario.id).stream().map(j -> j.archivoId).toList();
        adjuntos.deleteByTipoAndRefId(TIPO_FOTO, usuario.id);
        ids.forEach(this::borrar);
    }

    /** Ids de usuario que tienen foto de perfil. */
    public java.util.Set<Long> conFoto() {
        return adjuntos.findByTipo(TIPO_FOTO).stream().map(j -> j.refId).collect(java.util.stream.Collectors.toSet());
    }

    private void borrar(Long archivoId) {
        datos.deleteById(archivoId);
        archivos.deleteById(archivoId);
    }

    Archivo paraDescargar(Long id, Usuario usuario) {
        Archivo a = archivos.findById(id).orElseThrow(() -> ApiException.noEncontrado("el archivo"));
        boolean permitido = a.duenoId.equals(usuario.id) || adjuntos.findByArchivoId(id).stream()
                .anyMatch(j -> visores.orderedStream().anyMatch(v -> v.puedeVer(j.tipo, j.refId, usuario)));
        if (!permitido) throw ApiException.noEncontrado("el archivo");
        return a;
    }

    /** Foto de perfil de otro usuario, si existe y quien pregunta puede verla; si no, 404. */
    Archivo fotoVisible(Long usuarioId, Usuario yo) {
        boolean permitido = visores.orderedStream().anyMatch(v -> v.puedeVer(TIPO_FOTO, usuarioId, yo));
        if (!permitido) throw ApiException.noEncontrado("la foto");
        return adjuntos.findByTipoAndRefId(TIPO_FOTO, usuarioId).stream().findFirst()
                .flatMap(j -> archivos.findById(j.archivoId))
                .orElseThrow(() -> ApiException.noEncontrado("la foto"));
    }

    byte[] bytes(Long id) {
        return datos.findById(id).orElseThrow().datos;
    }

    static ArchivoDto dto(Archivo a) {
        boolean imagen = a.extension.equals("jpg") || a.extension.equals("jpeg") || a.extension.equals("png");
        return new ArchivoDto(a.id, a.nombre, a.extension, a.peso, imagen);
    }
}
