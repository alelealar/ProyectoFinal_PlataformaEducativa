package com.example.PanelAdministrativo.dto;

import java.util.List;

/**
 * Grupo ofertado en el periodo activo para el catálogo del storefront.
 * Incluye cupos agregados (nunca los alumnos inscritos), prerrequisitos y estado de seriación.
 *
 * @param id identificador único de la clase o grupo
 * @param clave clave o NRC del grupo
 * @param nombre nombre descriptivo del grupo
 * @param materiaClave clave oficial de la materia asociada
 * @param materiaNombre nombre de la materia asociada
 * @param creditos créditos académicos de la materia
 * @param docente nombre completo del docente asignado
 * @param cupoMaximo capacidad máxima del grupo
 * @param cupoDisponible lugares disponibles actualmente
 * @param horarios bloques de horario y aula del grupo
 * @param prerrequisitos lista de materias prerrequisito con indicador de aprobación
 * @param estadoSeriacion estado de cumplimiento de la seriación para el alumno autenticado
 */
public record ClaseCatalogoDTO(
        Long id,
        String clave,
        String nombre,
        String materiaClave,
        String materiaNombre,
        int creditos,
        String docente,
        int cupoMaximo,
        int cupoDisponible,
        List<HorarioDTO> horarios,
        List<PrerrequisitoDTO> prerrequisitos,
        EstadoSeriacion estadoSeriacion
) {

    /**
     * Constructor de compatibilidad para crear una instancia sin información previa de seriación.
     */
    public ClaseCatalogoDTO(
            Long id,
            String clave,
            String nombre,
            String materiaClave,
            String materiaNombre,
            int creditos,
            String docente,
            int cupoMaximo,
            int cupoDisponible,
            List<HorarioDTO> horarios
    ) {
        this(id, clave, nombre, materiaClave, materiaNombre, creditos, docente,
                cupoMaximo, cupoDisponible, horarios, List.of(), EstadoSeriacion.SIN_PRERREQUISITOS);
    }
}
