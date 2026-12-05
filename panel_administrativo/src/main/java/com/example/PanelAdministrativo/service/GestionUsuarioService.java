package com.example.PanelAdministrativo.service;

import com.example.PanelAdministrativo.dto.CuentaUsuarioDTO;
import com.example.PanelAdministrativo.dto.UsuarioEdicionFormDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.model.Carrera;
import com.example.PanelAdministrativo.model.Maestro;
import com.example.PanelAdministrativo.model.Rol;
import com.example.PanelAdministrativo.model.Usuario;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.repository.CarreraRepository;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.InscripcionRepository;
import com.example.PanelAdministrativo.repository.UsuarioRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Listado, edición y eliminación de cuentas registradas desde el panel administrativo.
 * El alta de cuentas sigue en {@link RegistroUsuarioService}.
 */
@Service
public class GestionUsuarioService {

    private static final String DOMINIO_INSTITUCIONAL = "@nexus.edu";
    private static final Pattern TELEFONO_VALIDO = Pattern.compile("^\\d{10}$");

    private final UsuarioRepository usuarioRepository;
    private final AlumnoRepository alumnoRepository;
    private final InscripcionRepository inscripcionRepository;
    private final ClaseRepository claseRepository;
    private final CarreraRepository carreraRepository;
    private final RegistroUsuarioService registroUsuarioService;
    private final FotoService fotoService;

    public GestionUsuarioService(UsuarioRepository usuarioRepository, AlumnoRepository alumnoRepository,
                                 InscripcionRepository inscripcionRepository, ClaseRepository claseRepository,
                                 CarreraRepository carreraRepository, RegistroUsuarioService registroUsuarioService,
                                 FotoService fotoService) {
        this.usuarioRepository = usuarioRepository;
        this.alumnoRepository = alumnoRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.claseRepository = claseRepository;
        this.carreraRepository = carreraRepository;
        this.registroUsuarioService = registroUsuarioService;
        this.fotoService = fotoService;
    }

    @Transactional(readOnly = true)
    public List<CuentaUsuarioDTO> listarCuentas(Long sesionUsuarioId) {
        return usuarioRepository.findAll(Sort.by("apellidoPaterno", "nombre")).stream()
                .map(usuario -> convertir(usuario, sesionUsuarioId))
                .toList();
    }

    @Transactional(readOnly = true)
    public CuentaUsuarioDTO obtenerCuenta(Long id, Long sesionUsuarioId) {
        return convertir(buscar(id), sesionUsuarioId);
    }

    @Transactional(readOnly = true)
    public UsuarioEdicionFormDTO obtenerFormulario(Long id) {
        Usuario usuario = buscar(id);
        UsuarioEdicionFormDTO form = new UsuarioEdicionFormDTO();
        form.setNombre(usuario.getNombre());
        form.setApellidoPaterno(usuario.getApellidoPaterno());
        form.setApellidoMaterno(usuario.getApellidoMaterno());
        form.setAliasCorreo(aliasDe(usuario.getCorreo()));
        form.setTelefono(usuario.getTelefono());
        if (usuario instanceof Alumno alumno && alumno.getCarrera() != null) {
            form.setCarreraId(alumno.getCarrera().getId());
        }
        return form;
    }

    /**
     * Actualiza los datos editables de la cuenta. El rol y el identificador institucional
     * (matrícula o número de empleado) no cambian.
     */
    @Transactional
    public void actualizar(Long id, UsuarioEdicionFormDTO form, MultipartFile foto) {
        Usuario usuario = buscar(id);

        String nombre = obligatorio(form.getNombre(), "El nombre es obligatorio.");
        String apellidoPaterno = obligatorio(form.getApellidoPaterno(), "El apellido paterno es obligatorio.");
        String apellidoMaterno = opcional(form.getApellidoMaterno());

        String correo = registroUsuarioService.normalizarCorreo(form.getAliasCorreo());
        if (usuarioRepository.existsByCorreoIgnoreCaseAndIdNot(correo, id)) {
            throw new BusinessRuleException("Ya existe otra cuenta con ese correo institucional.");
        }

        String telefono = opcional(form.getTelefono());
        if (telefono != null && !TELEFONO_VALIDO.matcher(telefono).matches()) {
            throw new BusinessRuleException("El teléfono debe tener exactamente 10 dígitos.");
        }

        if (usuario instanceof Alumno alumno) {
            if (form.getCarreraId() == null) {
                throw new BusinessRuleException("Selecciona la carrera del alumno.");
            }
            Carrera carrera = carreraRepository.findById(form.getCarreraId())
                    .orElseThrow(() -> new BusinessRuleException("La carrera seleccionada no existe."));
            alumno.setCarrera(carrera);
        }

        usuario.setNombre(nombre);
        usuario.setApellidoPaterno(apellidoPaterno);
        usuario.setApellidoMaterno(apellidoMaterno);
        usuario.setCorreo(correo);
        usuario.setCorreoInstitucional(correo);
        usuario.setTelefono(telefono);
        if (foto != null && !foto.isEmpty()) {
            usuario.setFotoUrl(fotoService.subirFoto(foto));
        }
        usuarioRepository.save(usuario);
    }

    /**
     * Elimina la cuenta si no tiene dependencias académicas ni administrativas.
     *
     * @throws BusinessRuleException con el motivo cuando la eliminación está bloqueada
     */
    @Transactional
    public void eliminar(Long id, Long sesionUsuarioId) {
        Usuario usuario = buscar(id);
        String motivo = motivoBloqueo(usuario, sesionUsuarioId);
        if (motivo != null) {
            throw new BusinessRuleException(motivo);
        }
        usuarioRepository.delete(usuario);
    }

    /**
     * Devuelve el motivo por el que la cuenta no puede eliminarse, o {@code null} si puede eliminarse.
     */
    private String motivoBloqueo(Usuario usuario, Long sesionUsuarioId) {
        if (Objects.equals(usuario.getId(), sesionUsuarioId)) {
            return "No puedes eliminar la cuenta con la que tienes la sesión iniciada.";
        }
        if (usuario.getRol() == Rol.ADMINISTRATIVO && usuarioRepository.countByRol(Rol.ADMINISTRATIVO) <= 1) {
            return "No se puede eliminar al último administrador del sistema.";
        }
        if (usuario instanceof Alumno alumno) {
            long inscripciones = inscripcionRepository.countByAlumno_Id(alumno.getId());
            if (inscripciones > 0) {
                return "El alumno tiene " + inscripciones + " inscripción(es) registrada(s).";
            }
            long pagos = alumnoRepository.contarPagos(alumno.getId());
            if (pagos > 0) {
                return "El alumno tiene " + pagos + " pago(s) registrado(s).";
            }
        }
        if (usuario instanceof Maestro maestro) {
            long clases = claseRepository.countByMaestro_Id(maestro.getId());
            if (clases > 0) {
                return "El docente tiene " + clases + " grupo(s) asignado(s).";
            }
        }
        return null;
    }

    private CuentaUsuarioDTO convertir(Usuario usuario, Long sesionUsuarioId) {
        String identificador = null;
        String carreraNombre = null;
        if (usuario instanceof Alumno alumno) {
            identificador = alumno.getMatricula();
            carreraNombre = alumno.getCarrera() != null ? alumno.getCarrera().getNombre() : null;
        } else if (usuario instanceof Maestro maestro) {
            identificador = maestro.getNumEmpleado();
        }

        String nombreCompleto = usuario.getNombre() + " " + usuario.getApellidoPaterno()
                + (usuario.getApellidoMaterno() != null ? " " + usuario.getApellidoMaterno() : "");

        return new CuentaUsuarioDTO(
                usuario.getId(),
                nombreCompleto,
                usuario.getCorreo(),
                usuario.getRol(),
                etiquetaRol(usuario.getRol()),
                identificador,
                carreraNombre,
                motivoBloqueo(usuario, sesionUsuarioId),
                usuario.getFotoUrl());
    }

    private Usuario buscar(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new BusinessRuleException("La cuenta solicitada no existe."));
    }

    private String etiquetaRol(Rol rol) {
        if (rol == null) {
            return "Sin rol";
        }
        return switch (rol) {
            case ALUMNO -> "Alumno";
            case MAESTRO -> "Docente";
            case ADMINISTRATIVO -> "Administrativo";
        };
    }

    private String aliasDe(String correo) {
        if (correo == null) {
            return "";
        }
        return correo.endsWith(DOMINIO_INSTITUCIONAL)
                ? correo.substring(0, correo.length() - DOMINIO_INSTITUCIONAL.length())
                : correo;
    }

    private String obligatorio(String valor, String mensaje) {
        String limpio = opcional(valor);
        if (limpio == null) {
            throw new BusinessRuleException(mensaje);
        }
        return limpio;
    }

    private String opcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim().replaceAll("\\s+", " ");
    }
}
