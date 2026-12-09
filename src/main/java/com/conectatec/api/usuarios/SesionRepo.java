package com.conectatec.api.usuarios;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SesionRepo extends JpaRepository<Sesion, String> {
    java.util.Optional<Sesion> findFirstByUsuarioIdOrderByExpiraDesc(Long usuarioId);
    void deleteByUsuarioId(Long usuarioId);
}
