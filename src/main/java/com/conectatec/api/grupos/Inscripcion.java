package com.conectatec.api.grupos;

import java.time.LocalDate;

import jakarta.persistence.*;

@Entity
@Table(name = "inscripcion", uniqueConstraints = @UniqueConstraint(columnNames = {"grupoId", "alumnoId"}))
public class Inscripcion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long grupoId;
    @Column(nullable = false) public Long alumnoId;
    @Column(nullable = false) public LocalDate fecha;
}
