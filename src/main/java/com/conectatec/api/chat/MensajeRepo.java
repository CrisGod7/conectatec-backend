package com.conectatec.api.chat;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MensajeRepo extends JpaRepository<Mensaje, Long> {
    List<Mensaje> findBySalaIdAndIdGreaterThanOrderById(Long salaId, Long id);
    Optional<Mensaje> findFirstBySalaIdOrderByIdDesc(Long salaId);
    long countBySalaIdAndIdGreaterThanAndAutorIdNot(Long salaId, Long id, Long autorId);
}
