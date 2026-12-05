package com.example.PanelAdministrativo.dto;

import com.example.PanelAdministrativo.model.Rol;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Vista de una cuenta registrada para el listado y la pantalla de edición.
 * {@code motivoBloqueoBorrado} es {@code null} cuando la cuenta puede eliminarse.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CuentaUsuarioDTO {
    private Long id;
    private String nombreCompleto;
    private String correo;
    private Rol rol;
    private String rolEtiqueta;
    /** Matrícula para alumnos, número de empleado para docentes, vacío para administrativos. */
    private String identificador;
    private String carreraNombre;
    private String motivoBloqueoBorrado;
    /** URL de la foto en Cloudinary; null si no tiene foto. */
    private String fotoUrl;
}
