package com.conectatec.api.archivos;

import jakarta.persistence.*;

@Entity
@Table(name = "archivo_datos")
public class ArchivoDatos {
    @Id public Long archivoId;
    @Lob @Column(nullable = false, columnDefinition = "LONGBLOB") public byte[] datos;
}
