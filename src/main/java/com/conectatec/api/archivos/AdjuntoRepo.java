package com.conectatec.api.archivos;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AdjuntoRepo extends JpaRepository<Adjunto, Long> {
    List<Adjunto> findByTipoAndRefId(String tipo, Long refId);
    List<Adjunto> findByArchivoId(Long archivoId);
    void deleteByTipoAndRefId(String tipo, Long refId);
    List<Adjunto> findByTipo(String tipo);
}
