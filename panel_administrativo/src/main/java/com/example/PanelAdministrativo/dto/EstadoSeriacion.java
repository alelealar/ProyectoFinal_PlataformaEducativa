package com.example.PanelAdministrativo.dto;

/**
 * Estado de cumplimiento de los prerrequisitos (seriación) de una materia
 * respecto al historial aprobado del alumno autenticado.
 */
public enum EstadoSeriacion {

    /**
     * La materia no tiene prerrequisitos configurados.
     */
    SIN_PRERREQUISITOS,

    /**
     * El alumno aprobó todos los prerrequisitos requeridos para cursar la materia.
     */
    CUMPLIDA,

    /**
     * Falta aprobar al menos un prerrequisito obligatorio; la inscripción está bloqueada.
     */
    BLOQUEADA
}
