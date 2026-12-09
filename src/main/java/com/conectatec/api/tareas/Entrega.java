package com.conectatec.api.tareas;

import java.time.LocalDate;

import jakarta.persistence.*;

@Entity
@Table(name = "entrega", uniqueConstraints = @UniqueConstraint(columnNames = {"tareaId", "alumnoId"}))
public class Entrega {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long tareaId;
    @Column(nullable = false) public Long alumnoId;
    @Column(length = 2000) public String comentario;
    @Column(nullable = false) public LocalDate fecha;
    public Integer calificacion;
    @Column(length = 1000) public String retroalimentacion;
    /** Última vez que el alumno entregó o el docente calificó. */
    public java.time.Instant actualizado;
}
