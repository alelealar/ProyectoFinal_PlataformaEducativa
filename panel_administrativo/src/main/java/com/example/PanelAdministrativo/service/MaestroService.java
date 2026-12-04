package com.example.PanelAdministrativo.service;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.exception.ResourceNotFoundException;
import com.example.PanelAdministrativo.exception.WrongPasswordException;
import com.example.PanelAdministrativo.model.Maestro;
import com.example.PanelAdministrativo.repository.MaestroRepository;
import com.example.PanelAdministrativo.util.BCryptUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class MaestroService {

    @Autowired
    MaestroRepository maestroRepository;

    public List<Maestro> listarMaestros(){

        return maestroRepository.findAll();
    }

    public Maestro buscarMaestroPorId(Long id){

        return maestroRepository.findById(id).orElse(null);
    }

    public Maestro agregarMaestro(Maestro maestro){
        if (maestro == null) {
            throw new BusinessRuleException("No se ha podido guardar correctamente al maestro.");
        }

        if (maestro.getNumEmpleado() != null) {
            String numEmpleadoLimpio = maestro.getNumEmpleado().trim();
            maestro.setNumEmpleado(numEmpleadoLimpio);

            if (maestroRepository.existsByNumEmpleadoIgnoreCase(numEmpleadoLimpio)) {
                throw new BusinessRuleException("Ya existe un maestro registrado con el numero de empleado: " + numEmpleadoLimpio);
            }
        }

        // Hashea la contraseña en texto plano con BCrypt antes de persistir en BD
        // para no almacenar credenciales legibles y mantener compatibilidad con validarContrasena.
        String contrasenaHash = BCryptUtils.hashContrasena(maestro.getContrasena());
        maestro.setContrasena(contrasenaHash);

        return maestroRepository.save(maestro);

    }

    public Optional<Maestro> actualizarMaestro(Long id, Maestro maestro){
        return maestroRepository.findById(id).map(
                maestroExistente -> {
                    maestroExistente.setNombre(maestro.getNombre());
                    maestroExistente.setApellidoPaterno(maestro.getApellidoPaterno());
                    maestroExistente.setApellidoMaterno(maestro.getApellidoMaterno());
                    maestroExistente.setCorreo(maestro.getCorreo());
                    maestroExistente.setCorreoInstitucional(maestro.getCorreoInstitucional());
                    maestroExistente.setTelefono(maestro.getTelefono());

                    return maestroRepository.save(maestroExistente);
                }
        );

    }

    public Optional<Maestro> actualizarMaestroParcial(Long id, Maestro maestro){
        return maestroRepository.findById(id).map(
                maestroExistente -> {
                    if(maestro.getNombre() != null) maestroExistente.setNombre(maestro.getNombre());
                    if(maestro.getApellidoPaterno() != null) maestroExistente.setApellidoPaterno(maestro.getApellidoPaterno());
                    if(maestro.getApellidoMaterno() != null) maestroExistente.setApellidoMaterno(maestro.getApellidoMaterno());
                    if(maestro.getCorreo() != null) maestroExistente.setCorreo(maestro.getCorreo());
                    if(maestro.getCorreoInstitucional() != null) maestroExistente.setCorreoInstitucional(maestro.getCorreoInstitucional());
                    if(maestro.getTelefono() != null) maestroExistente.setTelefono(maestro.getTelefono());

                    return maestroRepository.save(maestroExistente);
                }
        );

    }


    public void borrarMaestro(Long id){
        this.maestroRepository.deleteById(id);
    }

    public boolean validarContrasena(Long id, String contrasena){
        Maestro maestro = maestroRepository.findById(id).orElse(null);
        if(maestro != null){

            return BCryptUtils.verificarContrasena(contrasena, maestro.getContrasena());
        }


        throw new ResourceNotFoundException("No se ha encontrado al maestro con id: " + id);
    }


    public void cambiarContrasena(Long id, String antiguaContrasena, String nuevaContrasena){
        Maestro maestro = maestroRepository.findById(id).orElse(null);
        if (maestro != null) {
            if (BCryptUtils.verificarContrasena(antiguaContrasena, maestro.getContrasena())) {
                maestro.setContrasena(BCryptUtils.hashContrasena(nuevaContrasena));
                //guardamos todo el objeto de maestro con la contraeña actualizada
                maestroRepository.save(maestro);
                return;
            } else {
                throw new WrongPasswordException("La contraseña introducida no es correcta.");
            }
        }

        throw new ResourceNotFoundException("No se ha encontrado al maestro con id: " + id);
    }

}
