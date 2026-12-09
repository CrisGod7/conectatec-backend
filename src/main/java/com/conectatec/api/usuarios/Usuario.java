package com.conectatec.api.usuarios;

import jakarta.persistence.*;

@Entity
@Table(name = "usuario")
public class Usuario {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 100) public String nombre;
    @Column(nullable = false, length = 150) public String apellidos;
    @Column(nullable = false, length = 20, unique = true) public String numeroControl;
    @Column(nullable = false, length = 150, unique = true) public String correo;
    @Column(nullable = false, length = 72) public String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Rol rol;
    public boolean activo = true;
    /** Null en las cuentas creadas antes de guardar la fecha. */
    public java.time.Instant creado;

    public String nombreCompleto() {
        return nombre + " " + apellidos;
    }
}
