package com.example.PanelAdministrativo.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * Datos editables de un periodo escolar. Solo puede haber un periodo activo:
 * marcar {@code activo} desactiva automáticamente a los demás.
 */
@Data
@NoArgsConstructor
public class PeriodoFormDTO {
    private String nombrePeriodo;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fechaInicio;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fechaFin;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fechaInicioInscripcion;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fechaFinInscripcion;

    private boolean activo;
}
