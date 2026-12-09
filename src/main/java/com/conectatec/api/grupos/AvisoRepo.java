package com.conectatec.api.grupos;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AvisoRepo extends JpaRepository<Aviso, Long> {
    void deleteByGrupoId(Long grupoId);
    List<Aviso> findByGrupoIdOrderByIdDesc(Long grupoId);
    List<Aviso> findByGrupoIdAndCreadoAfterOrderById(Long grupoId, java.time.Instant desde);
}
