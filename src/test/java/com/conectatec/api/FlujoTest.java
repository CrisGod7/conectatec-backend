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
        assertEquals(1, pendientes.size());

        long alumnoId = pendientes.get(0).get("entrega").get("alumnoId").asLong();
        assertEquals(204, pedir(HttpMethod.PUT, "/api/docente/tareas/" + t + "/entregas/" + alumnoId, doc,
                Map.of("calificacion", 95, "retroalimentacion", "Bien")).getStatusCode().value());

        JsonNode vista = pedir(HttpMethod.GET, "/api/estudiante/tareas/" + t, alu, null).getBody();
        assertEquals("CALIFICADA", vista.get("estado").asText());
        assertEquals(95.0, vista.get("calificacion").asDouble());
        assertEquals(1, pedir(HttpMethod.GET, "/api/docente/resumen", doc, null)
                .getBody().get("entregasPorEstado").get(0).asInt());
    }
}
