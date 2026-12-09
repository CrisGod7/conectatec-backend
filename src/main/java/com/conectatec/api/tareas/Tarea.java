package com.conectatec.api.tareas;

import java.time.LocalDate;

import jakarta.persistence.*;

@Entity
@Table(name = "tarea")
public class Tarea {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long grupoId;
    @Column(nullable = false) public Long bloqueId;
    @Column(nullable = false, length = 150) public String titulo;
    @Column(nullable = false, length = 10) public String tipo;
    @Column(length = 2000) public String descripcion;
    @Column(nullable = false) public LocalDate publicada;
    @Column(nullable = false) public LocalDate vence;
}
