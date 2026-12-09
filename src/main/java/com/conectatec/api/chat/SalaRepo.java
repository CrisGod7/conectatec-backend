package com.conectatec.api.chat;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SalaRepo extends JpaRepository<Sala, Long> {
    List<Sala> findByUsuarioAOrUsuarioB(Long a, Long b);
    Optional<Sala> findByGrupoId(Long grupoId);
    Optional<Sala> findByUsuarioAAndUsuarioB(Long a, Long b);
    List<Sala> findByTipoAndUsuarioAOrTipoAndUsuarioB(String t1, Long a, String t2, Long b);
}
