package com.conectatec.api.usuarios;

import java.time.Instant;

import jakarta.persistence.*;

/** Solo se guarda el SHA-256 del token. */
@Entity
@Table(name = "sesion")
public class Sesion {
    @Id @Column(length = 64) public String tokenHash;
    @Column(nullable = false) public Long usuarioId;
    @Column(nullable = false) public Instant expira;
}
