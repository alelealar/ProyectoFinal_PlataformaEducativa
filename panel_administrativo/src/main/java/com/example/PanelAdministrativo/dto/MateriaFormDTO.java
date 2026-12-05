package com.example.PanelAdministrativo.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Datos capturados en el formulario de alta y edición de una materia, con sus prerrequisitos,
 * su plan de estudios y sus grupos del periodo activo.
 */
@Data
@NoArgsConstructor
public class MateriaFormDTO {

    private Long id;
    private String nombre;
    private String clave;
    private String descripcion;
    private Integer creditos = 8;
    private Long planEstudioId;
    private Integer semestreSugerido = 1;
    private boolean esOptativa;
    private List<Long> prerrequisitoIds = new ArrayList<>();
    private List<GrupoFormDTO> grupos = new ArrayList<>();
}
