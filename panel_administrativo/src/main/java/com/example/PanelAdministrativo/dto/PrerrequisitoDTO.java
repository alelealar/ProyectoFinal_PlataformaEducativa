package com.example.PanelAdministrativo.dto;

/**
 * Información resumida de una materia prerrequisito dentro del catálogo del storefront,
 * indicando si el alumno autenticado ya cuenta con ella aprobada.
 *
 * @param id identificador único de la materia prerrequisito
 * @param clave clave oficial de la materia prerrequisito
 * @param nombre nombre de la materia prerrequisito
 * @param aprobado {@code true} si el alumno ya aprobó esta materia
 */
public record PrerrequisitoDTO(
        Long id,
        String clave,
        String nombre,
        boolean aprobado
) {
}
