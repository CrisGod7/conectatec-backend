package com.conectatec.api.chat;

import jakarta.persistence.*;

/** GRUPO: una por grupo (grupoId). PRIVADO: entre usuarioA < usuarioB. */
@Entity
@Table(name = "sala", uniqueConstraints = {
        @UniqueConstraint(columnNames = "grupoId"),
        @UniqueConstraint(columnNames = {"usuarioA", "usuarioB"})})
public class Sala {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 10) public String tipo;
    public Long grupoId;
    public Long usuarioA;
    public Long usuarioB;
}
