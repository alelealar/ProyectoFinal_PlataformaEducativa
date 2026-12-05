package com.example.PanelAdministrativo.dto;

import com.example.PanelAdministrativo.model.Dia;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

/**
 * Bloque de horario capturado en el formulario de materias: un día, una hora de entrada y salida, y un aula.
 */
@Data
@NoArgsConstructor
public class HorarioFormDTO {

    private Dia dia;
    private LocalTime horaEntrada;
    private LocalTime horaSalida;
    private String aula;
}
