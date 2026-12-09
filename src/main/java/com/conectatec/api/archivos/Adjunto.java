package com.conectatec.api.archivos;

import jakarta.persistence.*;

/** Vincula un archivo con algo: TAREA, ENTREGA o MENSAJE. */
@Entity
@Table(name = "adjunto", indexes = @Index(columnList = "tipo,refId"))
public class Adjunto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long archivoId;
    @Column(nullable = false, length = 10) public String tipo;
    @Column(nullable = false) public Long refId;
}
