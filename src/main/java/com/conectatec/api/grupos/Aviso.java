package com.conectatec.api.grupos;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "aviso")
public class Aviso {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false) public Long grupoId;
    @Column(nullable = false, length = 1000) public String texto;
    @Column(nullable = false) public Instant creado;
}
