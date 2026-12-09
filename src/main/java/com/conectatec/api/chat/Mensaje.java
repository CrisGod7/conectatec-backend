package com.conectatec.api.chat;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "mensaje", indexes = @Index(columnList = "salaId,id"))
public class Mensaje {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long salaId;
    @Column(nullable = false) public Long autorId;
    @Column(nullable = false, length = 2000) public String texto;
    @Column(nullable = false) public Instant creado;
}
