package com.conectatec.api.grupos;

/** Lo que grupos necesita saber de tareas; lo implementa el módulo tareas. */
public interface ResumenTareas {
    int totalTareas(Long grupoId);
    int porCalificar(Long grupoId);
}
