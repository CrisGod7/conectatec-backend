package com.conectatec.api.chat;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LecturaRepo extends JpaRepository<Lectura, Long> {
    void deleteBySalaId(Long salaId);
    void deleteByUsuarioId(Long usuarioId);
    Optional<Lectura> findBySalaIdAndUsuarioId(Long salaId, Long usuarioId);
}
