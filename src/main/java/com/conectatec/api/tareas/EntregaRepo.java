package com.conectatec.api.tareas;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EntregaRepo extends JpaRepository<Entrega, Long> {
    List<Entrega> findByTareaId(Long tareaId);
    Optional<Entrega> findByTareaIdAndAlumnoId(Long tareaId, Long alumnoId);
}
