package com.conectatec.api.grupos;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InscripcionRepo extends JpaRepository<Inscripcion, Long> {
    List<Inscripcion> findByGrupoIdOrderById(Long grupoId);
    List<Inscripcion> findByAlumnoIdOrderById(Long alumnoId);
    void deleteByGrupoId(Long grupoId);
    long countByGrupoId(Long grupoId);
    void deleteByAlumnoId(Long alumnoId);
    Optional<Inscripcion> findByGrupoIdAndAlumnoId(Long grupoId, Long alumnoId);
}
