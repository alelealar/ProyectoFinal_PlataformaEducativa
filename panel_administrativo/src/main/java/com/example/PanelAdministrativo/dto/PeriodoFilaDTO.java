package com.example.PanelAdministrativo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Fila del listado de periodos. {@code motivoBloqueoBorrado} es {@code null} cuando el periodo puede eliminarse.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PeriodoFilaDTO {
    private Long id;
    private String nombrePeriodo;
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private boolean activo;
    private String motivoBloqueoBorrado;
}
