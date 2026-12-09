package com.conectatec.api.grupos;

import java.time.LocalDate;

import jakarta.persistence.*;

@Entity
@Table(name = "grupo")
public class Grupo {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 100) public String nombre;
    @Column(nullable = false, length = 100) public String materia;
    @Column(length = 300) public String descripcion;
    @Column(nullable = false, length = 7, unique = true) public String codigo;
    @Column(nullable = false) public Long docenteId;
    @Column(nullable = false) public LocalDate creado;
    public boolean activo = true;
}
