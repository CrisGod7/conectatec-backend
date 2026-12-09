package com.conectatec.api.grupos;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GrupoRepo extends JpaRepository<Grupo, Long> {
    List<Grupo> findByDocenteIdOrderById(Long docenteId);
    Optional<Grupo> findByCodigo(String codigo);
}
