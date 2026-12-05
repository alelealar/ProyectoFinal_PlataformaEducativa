package com.example.PanelAdministrativo.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Datos editables de una cuenta de usuario. El rol, la matrícula y el número de empleado
 * no forman parte de este formulario porque no se modifican después del alta.
 */
@Data
@NoArgsConstructor
public class UsuarioEdicionFormDTO {
    private String nombre;
    private String apellidoPaterno;
    private String apellidoMaterno;
    /** Alias del correo institucional; se acepta con o sin el dominio @nexus.edu. */
    private String aliasCorreo;
    private String telefono;
    /** Solo aplica a alumnos. */
    private Long carreraId;
}
