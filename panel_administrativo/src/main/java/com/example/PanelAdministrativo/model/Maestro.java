package com.example.PanelAdministrativo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Representa a un docente de la plataforma escolar.
 * Hereda de Usuario para compartir la información personal y de acceso,
 * agregando los atributos específicos del ámbito laboral/académico.
 *
 * @author Equipo 2 - Amarillo
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@SuperBuilder
@Entity
@Table(name = "maestros")
public class Maestro extends Usuario {

    /**
     * Número de empleado asignado al maestro.
     */
    @NotBlank(message = "El numero de empleado no puede estar vacio")
    @Size(min = 1, max = 20, message = "El numero de empleado debe tener entre 1 y 20 caracteres")
    @Column(name = "num_empleado", unique = true, nullable = false, length = 20)
    private String numEmpleado;


    @OneToMany(mappedBy = "maestro")
    private List<Clase> clases;


}