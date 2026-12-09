package com.conectatec.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import com.fasterxml.jackson.databind.JsonNode;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:prueba;MODE=MySQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "conectatec.semilla-password=Prueba123"})
class FlujoTest {

    @Autowired TestRestTemplate http;

    private ResponseEntity<JsonNode> pedir(HttpMethod m, String ruta, String token, Object cuerpo) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return http.exchange(ruta, m, new HttpEntity<>(cuerpo, h), JsonNode.class);
    }

    private long subirArchivo(String token, String nombre) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        return http.exchange("/api/archivos?nombre=" + nombre, HttpMethod.POST,
                new HttpEntity<>("contenido".getBytes(), h), JsonNode.class).getBody().get("id").asLong();
    }

    private String login(String correo) {
        return pedir(HttpMethod.POST, "/api/auth/login", null,
                Map.of("username", correo, "password", "Prueba123")).getBody().get("token").asText();
    }

    @Test
    void grupoTareaEntregaYCalificacion() {
        String doc = login("docente@conectatec.mx");
        String alu = login("alumno@conectatec.mx");

        JsonNode grupo = pedir(HttpMethod.POST, "/api/docente/grupos", doc,
                Map.of("nombre", "Móvil 6A", "materia", "Móvil")).getBody();
        long g = grupo.get("id").asLong();

        // Antes de unirse, el alumno no ve el grupo; un alumno no puede usar rutas de docente
        assertEquals(404, pedir(HttpMethod.GET, "/api/estudiante/grupos/" + g, alu, null).getStatusCode().value());
        assertEquals(403, pedir(HttpMethod.GET, "/api/docente/grupos", alu, null).getStatusCode().value());
        assertEquals(401, pedir(HttpMethod.GET, "/api/docente/grupos", "inventado", null).getStatusCode().value());

        Map<String, String> codigo = Map.of("codigo", grupo.get("codigoUnion").asText().toLowerCase());
        assertEquals(201, pedir(HttpMethod.POST, "/api/estudiante/grupos", alu, codigo).getStatusCode().value());
        assertEquals(409, pedir(HttpMethod.POST, "/api/estudiante/grupos", alu, codigo).getStatusCode().value());

        long b = pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/bloques", doc,
                Map.of("nombre", "Bloque 1")).getBody().get("id").asLong();
        long t = pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/bloques/" + b + "/tareas", doc,
                Map.of("titulo", "Práctica", "tipo", "TAREA", "fechaVence", "31/12/2099")).getBody().get("id").asLong();

        assertEquals(204, pedir(HttpMethod.PUT, "/api/estudiante/tareas/" + t + "/entrega", alu,
                Map.of("texto", "Mi respuesta")).getStatusCode().value());
        JsonNode pendientes = pedir(HttpMethod.GET, "/api/docente/por-calificar", doc, null).getBody();
        long alumnoId = 0;
        for (JsonNode p : pendientes) if (p.get("tarea").get("id").asLong() == t) alumnoId = p.get("entrega").get("alumnoId").asLong();
        assertEquals(true, alumnoId > 0);
        assertEquals(204, pedir(HttpMethod.PUT, "/api/docente/tareas/" + t + "/entregas/" + alumnoId, doc,
                Map.of("calificacion", 95, "retroalimentacion", "Bien")).getStatusCode().value());

        JsonNode vista = pedir(HttpMethod.GET, "/api/estudiante/tareas/" + t, alu, null).getBody();
        assertEquals("CALIFICADA", vista.get("estado").asText());
        assertEquals(95.0, vista.get("calificacion").asDouble());
        assertEquals(true, pedir(HttpMethod.GET, "/api/docente/resumen", doc, null)
                .getBody().get("entregasPorEstado").get(0).asInt() >= 1);
    }

    @Test
    void chatAvisosYArchivos() {
        String doc = login("docente@conectatec.mx");
        String alu = login("alumno@conectatec.mx");
        JsonNode grupo = pedir(HttpMethod.POST, "/api/docente/grupos", doc,
                Map.of("nombre", "Redes 5A", "materia", "Redes")).getBody();
        long g = grupo.get("id").asLong();
        pedir(HttpMethod.POST, "/api/estudiante/grupos", alu, Map.of("codigo", grupo.get("codigoUnion").asText()));

        // Avisos
        assertEquals(201, pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/avisos", doc,
                Map.of("texto", "Mañana no hay clase")).getStatusCode().value());
        assertEquals("Mañana no hay clase", pedir(HttpMethod.GET, "/api/estudiante/grupos/" + g + "/avisos", alu, null)
                .getBody().get(0).get("texto").asText());

        // Chat de grupo
        JsonNode salasAlumno = pedir(HttpMethod.GET, "/api/chat/salas", alu, null).getBody();
        long sala = 0;
        for (JsonNode s : salasAlumno) if (s.get("tipo").asText().equals("GRUPO") && s.get("nombre").asText().equals("Redes 5A")) sala = s.get("id").asLong();
        assertEquals(201, pedir(HttpMethod.POST, "/api/chat/salas/" + sala + "/mensajes", doc,
                Map.of("texto", "Hola grupo")).getStatusCode().value());
        JsonNode docSalas = pedir(HttpMethod.GET, "/api/chat/salas", doc, null).getBody();
        int noLeidos = 0;
        for (JsonNode s : salasAlumno) { }
        for (JsonNode s : pedir(HttpMethod.GET, "/api/chat/salas", alu, null).getBody()) if (s.get("id").asLong() == sala) noLeidos = s.get("noLeidos").asInt();
        assertEquals(1, noLeidos);
        JsonNode msgs = pedir(HttpMethod.GET, "/api/chat/salas/" + sala + "/mensajes?despues=0", alu, null).getBody();
        assertEquals(1, msgs.size());
        assertEquals(false, msgs.get(0).get("esMio").asBoolean());
        assertEquals(0, pedir(HttpMethod.GET, "/api/chat/no-leidos", alu, null).getBody().get("total").asInt());

        // Privado: solo docente y alumno del mismo grupo
        long alumnoId = msgs.size() == 0 ? 0 : pedir(HttpMethod.GET, "/api/docente/grupos/" + g + "/miembros", doc, null)
                .getBody().get(0).get("id").asLong();
        assertEquals(200, pedir(HttpMethod.POST, "/api/chat/privado", doc, Map.of("usuarioId", alumnoId)).getStatusCode().value());
        assertEquals(403, pedir(HttpMethod.POST, "/api/chat/privado", doc, Map.of("usuarioId", 1)).getStatusCode().value());

        // Archivos: el alumno sube y adjunta a una entrega; el docente lo descarga; otro alumno no
        long b = pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/bloques", doc, Map.of("nombre", "B")).getBody().get("id").asLong();
        long t = pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/bloques/" + b + "/tareas", doc,
                Map.of("titulo", "Lab", "tipo", "TAREA", "fechaVence", "31/12/2099")).getBody().get("id").asLong();
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(alu);
        h.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        ResponseEntity<JsonNode> subida = http.exchange("/api/archivos?nombre=lab.pdf", HttpMethod.POST,
                new HttpEntity<>("contenido".getBytes(), h), JsonNode.class);
        assertEquals(201, subida.getStatusCode().value());
        long archivo = subida.getBody().get("id").asLong();
        assertEquals(204, pedir(HttpMethod.PUT, "/api/estudiante/tareas/" + t + "/entrega", alu,
                Map.of("texto", "listo", "archivos", java.util.List.of(archivo))).getStatusCode().value());
        HttpHeaders hd = new HttpHeaders();
        hd.setBearerAuth(doc);
        assertEquals(200, http.exchange("/api/archivos/" + archivo, HttpMethod.GET, new HttpEntity<>(hd), byte[].class).getStatusCode().value());
        String otro = pedir(HttpMethod.POST, "/api/auth/registro", null, Map.of("nombre", "Otro", "apellidos", "Alumno",
                "numeroControl", "X1", "email", "otro@x.mx", "password", "Prueba1234")).getBody().get("token").asText();
        HttpHeaders ho = new HttpHeaders();
        ho.setBearerAuth(otro);
        assertEquals(404, http.exchange("/api/archivos/" + archivo, HttpMethod.GET, new HttpEntity<>(ho), String.class).getStatusCode().value());
        h.set("X-Test", "1");
        assertEquals(400, http.exchange("/api/archivos?nombre=virus.exe", HttpMethod.POST,
                new HttpEntity<>("x".getBytes(), h), JsonNode.class).getStatusCode().value());
        assertEquals(1, pedir(HttpMethod.GET, "/api/docente/tareas/" + t + "/entregas", doc, null)
                .getBody().get(0).get("archivos").size());
    }

    @Test
    void novedades() {
        String doc = login("docente@conectatec.mx");
        String alu = login("alumno@conectatec.mx");
        JsonNode grupo = pedir(HttpMethod.POST, "/api/docente/grupos", doc,
                Map.of("nombre", "Novedades 1A", "materia", "N")).getBody();
        long g = grupo.get("id").asLong();
        pedir(HttpMethod.POST, "/api/estudiante/grupos", alu, Map.of("codigo", grupo.get("codigoUnion").asText()));
        long desde = System.currentTimeMillis() - 1000;
        pedir(HttpMethod.POST, "/api/docente/grupos/" + g + "/avisos", doc, Map.of("texto", "Aviso nuevo"));
        JsonNode r = pedir(HttpMethod.GET, "/api/novedades?desde=" + desde, alu, null).getBody();
        boolean hay = false;
        for (JsonNode n : r.get("novedades")) if (n.get("tipo").asText().equals("AVISO")) hay = true;
        assertEquals(true, hay);
        // Sin novedades desde «ahora»
        long ahora = r.get("ahora").asLong();
        assertEquals(0, pedir(HttpMethod.GET, "/api/novedades?desde=" + ahora, alu, null).getBody().get("novedades").size());
        assertEquals(401, pedir(HttpMethod.GET, "/api/novedades?desde=0", null, null).getStatusCode().value());
    }

    @Test
    void administrador() {
        String adm = login("admin@conectatec.mx");
        String doc = login("docente@conectatec.mx");
        assertEquals(403, pedir(HttpMethod.GET, "/api/admin/resumen", doc, null).getStatusCode().value());
        JsonNode grupo = pedir(HttpMethod.POST, "/api/docente/grupos", doc,
                Map.of("nombre", "Admin 1A", "materia", "A")).getBody();
        long g = grupo.get("id").asLong();
        JsonNode r = pedir(HttpMethod.GET, "/api/admin/resumen", adm, null).getBody();
        assertEquals(true, r.get("usuarios").size() >= 3);
        boolean esta = false;
        for (JsonNode x : r.get("grupos")) if (x.get("id").asLong() == g) esta = true;
        assertEquals(true, esta);
        assertEquals(204, pedir(HttpMethod.PATCH, "/api/admin/grupos/" + g, adm, Map.of("activo", false)).getStatusCode().value() == 200 ? 204 : 0);
        // Un docente con grupos no se puede eliminar
        long docId = 0;
        for (JsonNode x : r.get("usuarios")) if (x.get("rol").asText().equals("DOCENTE")) docId = x.get("id").asLong();
        assertEquals(409, pedir(HttpMethod.DELETE, "/api/admin/usuarios/" + docId, adm, null).getStatusCode().value());
        assertEquals(204, pedir(HttpMethod.DELETE, "/api/admin/grupos/" + g, adm, null).getStatusCode().value());
        // PENDIENTE como rol
        long alumnoId = 0;
        for (JsonNode x : r.get("usuarios")) if (x.get("rol").asText().equals("ESTUDIANTE")) alumnoId = x.get("id").asLong();
        assertEquals(200, pedir(HttpMethod.PATCH, "/api/usuarios/" + alumnoId, adm, Map.of("rol", "PENDIENTE")).getStatusCode().value());
        pedir(HttpMethod.PATCH, "/api/usuarios/" + alumnoId, adm, Map.of("rol", "ESTUDIANTE"));
    }

    @Test
    void fotoDePerfil() {
        String t = login("alumno@conectatec.mx");
        var vacia = pedir(HttpMethod.GET, "/api/archivos/foto-perfil", t, null);
        assertEquals(200, vacia.getStatusCode().value());
        // Un PDF no sirve como foto
        long pdf = subirArchivo(t, "a.pdf");
        assertEquals(400, pedir(HttpMethod.PUT, "/api/archivos/foto-perfil", t, Map.of("archivoId", pdf)).getStatusCode().value());
        long jpg = subirArchivo(t, "foto.jpg");
        assertEquals(200, pedir(HttpMethod.PUT, "/api/archivos/foto-perfil", t, Map.of("archivoId", jpg)).getStatusCode().value());
        assertEquals(jpg, pedir(HttpMethod.GET, "/api/archivos/foto-perfil", t, null).getBody().get("archivoId").asLong());
        // Cambiarla borra la anterior
        long otra = subirArchivo(t, "otra.jpg");
        assertEquals(200, pedir(HttpMethod.PUT, "/api/archivos/foto-perfil", t, Map.of("archivoId", otra)).getStatusCode().value());
        assertEquals(404, pedir(HttpMethod.GET, "/api/archivos/" + jpg, t, null).getStatusCode().value());
        assertEquals(204, pedir(HttpMethod.DELETE, "/api/archivos/foto-perfil", t, null).getStatusCode().value());
        assertEquals(true, pedir(HttpMethod.GET, "/api/archivos/foto-perfil", t, null).getBody().get("archivoId").isNull());
    }

    private int estadoDe(String ruta, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return http.exchange(ruta, HttpMethod.GET, new HttpEntity<>(h), byte[].class).getStatusCode().value();
    }

    @Test
    void fotoVisibleSoloParaQuienComparteGrupo() {
        String doc = login("docente@conectatec.mx");
        String alu = login("alumno@conectatec.mx");
        String adm = login("admin@conectatec.mx");
        long id = 0;
        for (JsonNode x : pedir(HttpMethod.GET, "/api/admin/resumen", adm, null).getBody().get("usuarios"))
            if (x.get("correo").asText().equals("alumno@conectatec.mx")) id = x.get("id").asLong();
        long foto = subirArchivo(alu, "yo.jpg");
        assertEquals(200, pedir(HttpMethod.PUT, "/api/archivos/foto-perfil", alu, Map.of("archivoId", foto)).getStatusCode().value());
        String ruta = "/api/archivos/foto-perfil/" + id;
        // Él mismo y el administrador la ven
        assertEquals(200, estadoDe(ruta, alu));
        assertEquals(200, estadoDe(ruta, adm));
        // Un alumno ajeno que no comparte grupo no la ve
        String otro = pedir(HttpMethod.POST, "/api/auth/registro", null, Map.of("nombre", "Ajeno", "apellidos", "Fotos",
                "numeroControl", "99999999", "email", "ajeno.fotos@conectatec.mx", "password", "Clave1234")).getBody().get("token").asText();
        assertEquals(404, estadoDe(ruta, otro));
        // El docente la ve cuando el alumno entra a uno de sus grupos
        JsonNode grupo = pedir(HttpMethod.POST, "/api/docente/grupos", doc, Map.of("nombre", "Fotos 1A", "materia", "Fotos")).getBody();
        pedir(HttpMethod.POST, "/api/estudiante/grupos", alu, Map.of("codigo", grupo.get("codigoUnion").asText()));
        assertEquals(200, estadoDe(ruta, doc));
        // Sin foto no hay nada que ver
        pedir(HttpMethod.DELETE, "/api/archivos/foto-perfil", alu, null);
        assertEquals(404, estadoDe(ruta, doc));
    }
}
