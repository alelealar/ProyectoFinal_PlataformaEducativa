package com.example.PanelAdministrativo.service;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.exception.ResourceNotFoundException;
import com.example.PanelAdministrativo.exception.WrongPasswordException;
import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.util.BCryptUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class AlumnoService {

    @Autowired
    private AlumnoRepository alumnoRepository;


    public List<Alumno> listarAlumnos() {

        return alumnoRepository.findAll();

    }


    public Alumno buscarAlumnoPorId(Long id) {

        return alumnoRepository.findById(id).orElse(null);
    }


    public Alumno agregarAlumno(Alumno alumno) {
        if (alumno != null) {
            String contrasenaHash = BCryptUtils.hashContrasena(alumno.getContrasena());
            alumno.setContrasena(contrasenaHash);

            return alumnoRepository.save(alumno);

        }

        throw new BusinessRuleException("No se ha podido guardar al alumno debido a un error con los datos.");

    }

    public Optional<Alumno> actualizarAlumno(Long id, Alumno alumno) {
        return alumnoRepository.findById(id).map(
                alumnoExistente -> {
                    //revisar que datos si pueden modificarse y cuales no

                    alumnoExistente.setNombre(alumno.getNombre());
                    alumnoExistente.setApellidoPaterno(alumno.getApellidoPaterno());
                    alumnoExistente.setApellidoMaterno(alumno.getApellidoMaterno());
                    alumnoExistente.setCorreo(alumno.getCorreo());
                    alumnoExistente.setCorreoInstitucional(alumno.getCorreoInstitucional());
                    alumnoExistente.setTelefono(alumno.getTelefono());

                    //no sé si carrera se pueda cambiar tan facilment desde aqui revisar
                    //alumnoExistente.setCarrera(alumno.getCarrera());


                    return alumnoRepository.save(alumnoExistente);
                }
        );
    }


    public Optional<Alumno> actualizarAlumnoParcial(Long id, Alumno alumno) {
        return alumnoRepository.findById(id).map(
                alumnoExistente -> {
                    //revisar que datos si pueden modificarse y cuales no

                    if (alumno.getNombre() != null) alumnoExistente.setNombre(alumno.getNombre());
                    if (alumno.getApellidoPaterno() != null)
                        alumnoExistente.setApellidoPaterno(alumno.getApellidoPaterno());
                    if (alumno.getApellidoMaterno() != null)
                        alumnoExistente.setApellidoMaterno(alumno.getApellidoMaterno());
                    if (alumno.getCorreo() != null) alumnoExistente.setCorreo(alumno.getCorreo());
                    if (alumno.getCorreoInstitucional() != null)
                        alumnoExistente.setCorreoInstitucional(alumno.getCorreoInstitucional());
                    if (alumno.getTelefono() != null) alumnoExistente.setTelefono(alumno.getTelefono());

                    //no sé si carrera se pueda cambiar tan facilment desde aqui revisar
                    //alumnoExistente.setCarrera(alumno.getCarrera());


                    return alumnoRepository.save(alumnoExistente);
                }
        );
    }

    public void borrarAlumno(Long id) {
        alumnoRepository.deleteById(id);

    }


    public void cambiarContrasena(Long id, String antiguaContrasena, String nuevaContrasena){
        Alumno alumno = alumnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No se ha encontrado al alumno con id: " + id));

        if (!BCryptUtils.verificarContrasena(antiguaContrasena, alumno.getContrasena())) {
            throw new WrongPasswordException("La contraseña introducida no es correcta.");
        }

        alumno.setContrasena(BCryptUtils.hashContrasena(nuevaContrasena));
        alumnoRepository.save(alumno);
    }

    /**
     * Guarda la URL de la foto de perfil del alumno.
     *
     * @param id identificador del alumno autenticado
     * @param fotoUrl URL segura de la imagen en Cloudinary
     */
    public void actualizarFoto(Long id, String fotoUrl) {
        Alumno alumno = alumnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No se ha encontrado al alumno con id: " + id));
        alumno.setFotoUrl(fotoUrl);
        alumnoRepository.save(alumno);
    }

    /**
     * Valida matrícula y contraseña del alumno. La comparación usa BCrypt.
     *
     * @return el alumno autenticado, o vacío si las credenciales no son válidas
     */
    public Optional<Alumno> autenticarAlumno(String matricula, String contrasena) {
        if (matricula == null || contrasena == null) {
            return Optional.empty();
        }

        return alumnoRepository.findByMatricula(matricula.trim())
                .filter(alumno -> BCryptUtils.verificarContrasena(contrasena, alumno.getContrasena()));
    }

    /**
     * Cuenta los alumnos distintos con al menos una inscripción no dada de baja
     * en el periodo escolar indicado.
     *
     * @param periodoId identificador del periodo escolar
     * @return número de alumnos matriculados activos en el periodo
     */
    public long contarMatriculadosActivos(Long periodoId) {
        return alumnoRepository.contarMatriculadosActivos(periodoId, EstadoInscripcion.BAJA);
    }

}
