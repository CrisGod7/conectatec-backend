package com.conectatec.api.archivos;

import java.time.Instant;

import jakarta.persistence.*;

/** Datos del archivo; los bytes viven en {@link ArchivoDatos} para no cargarlos al listar. */
@Entity
@Table(name = "archivo")
public class Archivo {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 150) public String nombre;
    @Column(nullable = false, length = 10) public String extension;
    public long peso;
    @Column(nullable = false) public Long duenoId;
    @Column(nullable = false) public Instant creado;
}
