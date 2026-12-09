package com.conectatec.api.chat;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.conectatec.api.usuarios.Acceso;

/** Chat de grupo y privado docente–alumno. La app consulta cada pocos segundos con ?despues=. */
@RestController
@RequestMapping("/api/chat")
class ChatController {

    record Envio(String texto, List<Long> archivos) {}
    record Privado(Long usuarioId) {}

    private final Chat chat;
    private final Acceso acceso;

    ChatController(Chat chat, Acceso acceso) {
        this.chat = chat;
        this.acceso = acceso;
    }

    @GetMapping("/salas")
    List<Chat.SalaDto> salas(@RequestHeader("Authorization") String auth) {
        return chat.salasDe(acceso.exigir(auth));
    }

    @GetMapping("/salas/{id}")
    Chat.SalaDto sala(@RequestHeader("Authorization") String auth, @PathVariable Long id) {
        return chat.sala(id, acceso.exigir(auth));
    }

    @PostMapping("/privado")
    Chat.SalaDto privado(@RequestHeader("Authorization") String auth, @RequestBody Privado p) {
        return chat.abrirPrivado(acceso.exigir(auth), p.usuarioId());
    }

    @GetMapping("/salas/{id}/mensajes")
    List<Chat.MensajeDto> mensajes(@RequestHeader("Authorization") String auth, @PathVariable Long id,
                                   @RequestParam(defaultValue = "0") long despues) {
        return chat.leer(id, despues, acceso.exigir(auth));
    }

    @PostMapping("/salas/{id}/mensajes")
    @ResponseStatus(HttpStatus.CREATED)
    Chat.MensajeDto enviar(@RequestHeader("Authorization") String auth, @PathVariable Long id, @RequestBody Envio e) {
        return chat.enviar(id, e.texto(), e.archivos(), acceso.exigir(auth));
    }

    @GetMapping("/no-leidos")
    Map<String, Integer> noLeidos(@RequestHeader("Authorization") String auth) {
        return Map.of("total", chat.noLeidos(acceso.exigir(auth)));
    }
}
