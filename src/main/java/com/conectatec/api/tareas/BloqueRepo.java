package com.conectatec.api.tareas;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BloqueRepo extends JpaRepository<Bloque, Long> {
    List<Bloque> findByGrupoIdOrderByNumero(Long grupoId);
    void deleteByGrupoId(Long grupoId);
}
