package com.conectatec.api.tareas;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TareaRepo extends JpaRepository<Tarea, Long> {
    List<Tarea> findByGrupoIdOrderByVence(Long grupoId);
    void deleteByGrupoId(Long grupoId);
}
