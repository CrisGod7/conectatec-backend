package com.conectatec.api.archivos;

import com.conectatec.api.usuarios.Usuario;

/** Cada módulo que adjunta archivos dice quién puede verlos; así archivos no depende de ellos. */
public interface VisorArchivos {
    boolean puedeVer(String tipo, Long refId, Usuario usuario);
}
