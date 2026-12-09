package com.conectatec.api.tareas;

import jakarta.persistence.*;

@Entity
@Table(name = "bloque", uniqueConstraints = @UniqueConstraint(columnNames = {"grupoId", "numero"}))
public class Bloque {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long grupoId;
    public int numero;
    @Column(nullable = false, length = 100) public String nombre;
}
