package com.conectatec.api.chat;

import jakarta.persistence.*;

/** Último mensaje que cada usuario ya vio en una sala. */
@Entity
@Table(name = "lectura", uniqueConstraints = @UniqueConstraint(columnNames = {"salaId", "usuarioId"}))
public class Lectura {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long salaId;
    @Column(nullable = false) public Long usuarioId;
    public long ultimoId;
}
