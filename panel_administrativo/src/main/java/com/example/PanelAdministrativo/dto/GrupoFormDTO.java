package com.example.PanelAdministrativo.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Grupo capturado en el formulario de materias. Si {@code claseId} es nulo, el grupo es nuevo.
 */
@Data
@NoArgsConstructor
public class GrupoFormDTO {

    private Long claseId;
    private String nrc;
    private Long docenteId;
    private Integer cupoMaximo;
    private List<HorarioFormDTO> horarios = new ArrayList<>();
}
