package com.example.PanelAdministrativo.service;

import com.example.PanelAdministrativo.dto.ClaseCatalogoDTO;
import com.example.PanelAdministrativo.dto.EstadoSeriacion;
import com.example.PanelAdministrativo.dto.HistorialItemDTO;
import com.example.PanelAdministrativo.dto.HorarioDTO;
import com.example.PanelAdministrativo.dto.InscripcionAlumnoDTO;
import com.example.PanelAdministrativo.dto.PrerrequisitoDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.exception.ResourceNotFoundException;
import com.example.PanelAdministrativo.model.*;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.InscripcionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestión y consultas de carga académica para el storefront: catálogo del periodo activo
 * con evaluación de seriación, inscripciones activas, validación de empalmes, bajas
 * e historial de periodos archivados.
 */
@Service
public class CargaAcademicaService {

    private final ClaseRepository claseRepository;
    private final InscripcionRepository inscripcionRepository;
    private final MateriaService materiaService;
    private final AlumnoRepository alumnoRepository;

    public CargaAcademicaService(ClaseRepository claseRepository,
                                 InscripcionRepository inscripcionRepository,
                                 MateriaService materiaService, AlumnoRepository alumnoRepository) {
        this.claseRepository = claseRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.materiaService = materiaService;
        this.alumnoRepository = alumnoRepository;
    }

    /**
     * Obtiene el catálogo de clases del periodo activo sin contexto de alumno autenticado.
     *
     * @return lista de grupos ofertados en el periodo activo
     */
    @Transactional(readOnly = true)
    public List<ClaseCatalogoDTO> obtenerCatalogoActivo() {
        return obtenerCatalogoActivo(null);
    }

    /**
     * Obtiene el catálogo de clases del periodo activo evaluando los prerrequisitos
     * y el estado de seriación respecto a las materias aprobadas del alumno.
     *
     * @param alumnoId identificador del alumno autenticado; si es {@code null}, los prerrequisitos se marcan sin aprobar
     * @return lista de grupos ofertados en el periodo activo con información de seriación
     */
    @Transactional(readOnly = true)
    public List<ClaseCatalogoDTO> obtenerCatalogoActivo(Long alumnoId) {
        Optional<PeriodoEscolar> periodoOpt = materiaService.obtenerPeriodoActivo();
        if (periodoOpt.isEmpty()) {
            return List.of();
        }

        List<Clase> clases = claseRepository.findByPeriodoEscolar_Id(periodoOpt.get().getId());
        if (clases.isEmpty()) {
            return List.of();
        }

        Set<Long> materiasAprobadasIds = obtenerMateriasAprobadasIds(alumnoId);
        return clases.stream()
                .map(clase -> aCatalogo(clase, materiasAprobadasIds))
                .toList();
    }

    /**
     * Consulta las inscripciones activas (no dadas de baja) del alumno en el periodo activo.
     *
     * @param alumnoId identificador del alumno
     * @return lista de inscripciones activas con el detalle de cada grupo
     */
    @Transactional(readOnly = true)
    public List<InscripcionAlumnoDTO> obtenerInscripcionesActivas(Long alumnoId) {
        Optional<PeriodoEscolar> periodoOpt = materiaService.obtenerPeriodoActivo();
        if (periodoOpt.isEmpty()) {
            return List.of();
        }

        List<Inscripcion> activas = inscripcionRepository
                .findActivasDelPeriodo(alumnoId, periodoOpt.get().getId(), EstadoInscripcion.BAJA);
        if (activas.isEmpty()) {
            return List.of();
        }

        Set<Long> materiasAprobadasIds = obtenerMateriasAprobadasIds(alumnoId);
        return activas.stream()
                .map(inscripcion -> aInscripcion(inscripcion, materiasAprobadasIds))
                .toList();
    }

    /**
     * Consulta el historial académico de periodos archivados del alumno.
     *
     * @param alumnoId identificador del alumno
     * @return lista de materias cursadas en periodos anteriores
     */
    @Transactional(readOnly = true)
    public List<HistorialItemDTO> obtenerHistorial(Long alumnoId) {
        return inscripcionRepository.findHistorialArchivado(alumnoId, EstadoInscripcion.BAJA).stream()
                .map(this::aHistorial)
                .toList();
    }

    /**
     * Inscribe al alumno en los grupos solicitados dentro del periodo activo, validando:
     * existencia del periodo y alumno, pertenencia al periodo, no duplicidad, cumplimiento
     * de seriación (prerrequisitos aprobados), ausencia de empalmes de horario contra
     * inscripciones activas y demás clases de la solicitud, y cupo disponible bajo bloqueo
     * pesimista de escritura para evitar sobreinscripciones concurrentes.
     *
     * @param alumnoId identificador del alumno autenticado
     * @param claseIds identificadores de las clases a inscribir
     * @return lista actualizada de inscripciones activas del alumno en el periodo
     * @throws ResponseStatusException con estado {@code 409 CONFLICT} si falta un prerrequisito aprobado o existe empalme horario
     */
    @Transactional
    public List<InscripcionAlumnoDTO> inscribirClases(Long alumnoId, List<Long> claseIds) {
        if (claseIds == null || claseIds.isEmpty()) {
            throw new BusinessRuleException("Debes seleccionar al menos una clase para inscribir.");
        }

        List<Long> idsOrdenados = claseIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (idsOrdenados.isEmpty()) {
            throw new BusinessRuleException("Debes seleccionar al menos una clase para inscribir.");
        }

        //Verificar que exista un periodo activo
        PeriodoEscolar periodoActivo = materiaService.obtenerPeriodoActivo()
                .orElseThrow(() -> new BusinessRuleException("No hay un periodo escolar activo."));

        // Busca el alumno
        Alumno alumno = alumnoRepository.findById(alumnoId)
                .orElseThrow(() -> new ResourceNotFoundException("Alumno no encontrado."));

        //busca las clases activas del periodo
        List<Inscripcion> activasActuales = inscripcionRepository.findActivasDelPeriodo(
                alumnoId, periodoActivo.getId(), EstadoInscripcion.BAJA);

        Set<Long> clasesYaInscritas = new HashSet<>();
        List<Clase> clasesEnHorario = new ArrayList<>();
        for (Inscripcion inscripcion : activasActuales) {
            if (inscripcion.getClase() != null) {
                clasesYaInscritas.add(inscripcion.getClase().getId());
                clasesEnHorario.add(inscripcion.getClase());
            }
        }

        Set<Long> materiasAprobadasIds = obtenerMateriasAprobadasIds(alumnoId);

        // Bloquear en orden ascendente y validar todas las clases antes de persistir
        List<Clase> clasesPorInscribir = new ArrayList<>();
        for (Long claseId : idsOrdenados) {
            Clase clase = claseRepository.findByIdWithLock(claseId)
                    .orElseThrow(() -> new ResourceNotFoundException("La clase con ID " + claseId + " no existe."));

            if (clase.getPeriodoEscolar() == null
                    || !clase.getPeriodoEscolar().getId().equals(periodoActivo.getId())) {
                throw new BusinessRuleException("La clase " + clase.getClave() + " no pertenece al periodo activo.");
            }

            if (clasesYaInscritas.contains(clase.getId())) {
                throw new BusinessRuleException("Ya estás inscrito en la clase " + clase.getClave() + ".");
            }

            validarSeriacion(clase, materiasAprobadasIds);
            validarEmpalmeHorario(clase, clasesEnHorario);
            validarCupoDisponible(clase);

            clasesPorInscribir.add(clase);
            clasesEnHorario.add(clase);
        }

        for (Clase clase : clasesPorInscribir) {
            Inscripcion nueva = new Inscripcion();
            nueva.setAlumno(alumno);
            nueva.setClase(clase);
            nueva.setFechaInscripcion(LocalDateTime.now());
            nueva.setEstado(EstadoInscripcion.INSCRITA);
            inscripcionRepository.save(nueva);
        }

        return obtenerInscripcionesActivas(alumnoId);
    }

    /**
     * Da de baja una inscripción activa perteneciente al alumno en el periodo activo.
     *
     * @param alumnoId identificador del alumno autenticado
     * @param inscripcionId identificador de la inscripción a dar de baja
     */
    @Transactional
    public void darDeBajaInscripcion(Long alumnoId, Long inscripcionId) {
        Optional<PeriodoEscolar> periodoOpt = materiaService.obtenerPeriodoActivo();
        if (periodoOpt.isEmpty()) {
            throw new BusinessRuleException("No hay un periodo escolar activo.");
        }
        PeriodoEscolar periodoActivo = periodoOpt.get();

        Optional<Inscripcion> inscripcionOpt = inscripcionRepository.findById(inscripcionId);
        if (inscripcionOpt.isEmpty()) {
            throw new ResourceNotFoundException("No se encontró la inscripción con ID " + inscripcionId + ".");
        }
        Inscripcion inscripcion = inscripcionOpt.get();

        //que no quieran dar de baja de clases a otro alumno
        if (!inscripcion.getAlumno().getId().equals(alumnoId)) {
            throw new BusinessRuleException("No tienes permiso para dar de baja una inscripción de otro alumno.");
        }

        //que sea del periodo activo
        if (!inscripcion.getClase().getPeriodoEscolar().getId().equals(periodoActivo.getId())) {
            throw new BusinessRuleException("Solo puedes dar de baja materias del periodo escolar activo.");
        }

        //que no este dada de baja ya
        if (inscripcion.getEstado() == EstadoInscripcion.BAJA) {
            throw new BusinessRuleException("La inscripción ya se encuentra dada de baja.");
        }

        inscripcion.setEstado(EstadoInscripcion.BAJA);
        inscripcionRepository.save(inscripcion);
    }

    private Set<Long> obtenerMateriasAprobadasIds(Long alumnoId) {
        if (alumnoId == null) {
            return Set.of();
        }
        List<Long> ids = inscripcionRepository.findMateriaIdsAprobadas(alumnoId, EstadoInscripcion.APROBADA);
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(ids);
    }

    /**
     * Verifica que el alumno haya aprobado todos los prerrequisitos de la materia de la clase.
     * Rechaza la inscripción con {@code 409 CONFLICT} indicando el nombre de los prerrequisitos faltantes.
     */
    private void validarSeriacion(Clase clase, Set<Long> materiasAprobadasIds) {
        List<PrerrequisitoDTO> faltantes = construirPrerrequisitos(clase.getMateria(), materiasAprobadasIds).stream()
                .filter(prereq -> !prereq.aprobado())
                .toList();

        if (!faltantes.isEmpty()) {
            String nombresFaltantes = faltantes.stream()
                    .map(prereq -> prereq.nombre() != null && !prereq.nombre().isBlank()
                            ? prereq.nombre()
                            : prereq.clave())
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", "));
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No puedes inscribir " + nombreDescriptivoClase(clase)
                            + " porque falta aprobar el prerrequisito: " + nombresFaltantes + "."
            );
        }
    }

    /**
     * Compara cada bloque de horario de {@code claseNueva} contra los de {@code clasesExistentes}
     * (inscripciones activas y clases previas del mismo request) y rechaza con {@code 409 CONFLICT}
     * si existe traslape.
     */
    private void validarEmpalmeHorario(Clase claseNueva, List<Clase> clasesExistentes) {
        List<HorarioClase> horariosNuevos = claseNueva.getHorarios();
        if (horariosNuevos == null || horariosNuevos.isEmpty() || clasesExistentes.isEmpty()) {
            return;
        }

        for (Clase claseExistente : clasesExistentes) {
            List<HorarioClase> horariosExistentes = claseExistente.getHorarios();
            if (horariosExistentes == null || horariosExistentes.isEmpty()) {
                continue;
            }
            for (HorarioClase horarioNuevo : horariosNuevos) {
                if (horarioNuevo == null) {
                    continue;
                }
                for (HorarioClase horarioExistente : horariosExistentes) {
                    if (horarioNuevo.seEmpalmaCon(horarioExistente)) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "La clase " + nombreDescriptivoClase(claseNueva)
                                        + " se empalma en horario con " + nombreDescriptivoClase(claseExistente)
                                        + " (" + formatearBloqueHorario(horarioExistente) + ")."
                        );
                    }
                }
            }
        }
    }

    /**
     * Verifica que la clase disponga de al menos un cupo libre consultando las inscripciones
     * activas confirmadas con bloqueo pesimista para evitar sobreventa bajo concurrencia.
     *
     * @param clase clase previamente bloqueada con {@code PESSIMISTIC_WRITE}
     */
    private void validarCupoDisponible(Clase clase) {
        int inscritosMemoria = Math.max(clase.getCupoMaximo() - clase.getCupoDisponible(), 0);
        List<Inscripcion> activasClase = inscripcionRepository
                .findActivasPorClaseWithLock(clase.getId(), EstadoInscripcion.BAJA);
        int inscritosDb = activasClase == null ? 0 : activasClase.size();
        int inscritosReales = Math.max(inscritosMemoria, inscritosDb);
        if (clase.getCupoMaximo() - inscritosReales <= 0) {
            throw new BusinessRuleException("La clase " + clase.getClave() + " ya no tiene cupo disponible.");
        }
    }

    private List<PrerrequisitoDTO> construirPrerrequisitos(Materia materia, Set<Long> materiasAprobadasIds) {
        if (materia == null || materia.getPrerrequisitos() == null || materia.getPrerrequisitos().isEmpty()) {
            return List.of();
        }
        return materia.getPrerrequisitos().stream()
                .filter(Objects::nonNull)
                .map(prereq -> new PrerrequisitoDTO(
                        prereq.getId(),
                        prereq.getClave(),
                        prereq.getNombre(),
                        prereq.getId() != null && materiasAprobadasIds.contains(prereq.getId())))
                .toList();
    }

    private EstadoSeriacion calcularEstadoSeriacion(List<PrerrequisitoDTO> prerrequisitos) {
        if (prerrequisitos.isEmpty()) {
            return EstadoSeriacion.SIN_PRERREQUISITOS;
        }
        boolean todosAprobados = prerrequisitos.stream().allMatch(PrerrequisitoDTO::aprobado);
        return todosAprobados ? EstadoSeriacion.CUMPLIDA : EstadoSeriacion.BLOQUEADA;
    }

    private String nombreDescriptivoClase(Clase clase) {
        if (clase == null) {
            return "la clase";
        }
        String nombreGrupo = clase.getNombre();
        String nombreMateria = clase.getMateria() != null ? clase.getMateria().getNombre() : null;
        if (nombreMateria != null && !nombreMateria.isBlank()) {
            if (nombreGrupo != null && !nombreGrupo.isBlank()
                    && !nombreGrupo.equalsIgnoreCase(nombreMateria)) {
                return nombreMateria + " (" + nombreGrupo + ")";
            }
            return nombreMateria;
        }
        if (nombreGrupo != null && !nombreGrupo.isBlank()) {
            return nombreGrupo;
        }
        return clase.getClave() != null ? clase.getClave() : "la clase";
    }

    private String formatearBloqueHorario(HorarioClase horario) {
        return horario.getDias() + " " + horario.getHoraEntrada() + "-" + horario.getHoraSalida();
    }

    private InscripcionAlumnoDTO aInscripcion(Inscripcion inscripcion, Set<Long> materiasAprobadasIds) {
        return new InscripcionAlumnoDTO(
                inscripcion.getId(),
                inscripcion.getEstado(),
                inscripcion.getFechaInscripcion(),
                aCatalogo(inscripcion.getClase(), materiasAprobadasIds));
    }

    private HistorialItemDTO aHistorial(Inscripcion inscripcion) {
        Clase clase = inscripcion.getClase();
        Materia materia = clase.getMateria();
        return new HistorialItemDTO(
                clase.getPeriodoEscolar().getNombrePeriodo(),
                materia == null ? null : materia.getClave(),
                materia == null ? null : materia.getNombre(),
                materia == null ? 0 : materia.getCreditos(),
                inscripcion.getCalificacion(),
                inscripcion.getEstado());
    }

    private ClaseCatalogoDTO aCatalogo(Clase clase, Set<Long> materiasAprobadasIds) {
        Materia materia = clase.getMateria();
        Maestro maestro = clase.getMaestro();
        String docente = maestro == null ? null : maestro.getNombre() + " " + maestro.getApellidoPaterno();
        List<HorarioDTO> horarios = clase.getHorarios() == null ? List.of() : clase.getHorarios().stream()
                .map(h -> new HorarioDTO(h.getDias(), h.getHoraEntrada(), h.getHoraSalida(), h.getAula()))
                .toList();
        List<PrerrequisitoDTO> prerrequisitos = construirPrerrequisitos(materia, materiasAprobadasIds);
        EstadoSeriacion estadoSeriacion = calcularEstadoSeriacion(prerrequisitos);

        return new ClaseCatalogoDTO(
                clase.getId(),
                clase.getClave(),
                clase.getNombre(),
                materia == null ? null : materia.getClave(),
                materia == null ? null : materia.getNombre(),
                materia == null ? 0 : materia.getCreditos(),
                docente,
                clase.getCupoMaximo(),
                clase.getCupoDisponible(),
                horarios,
                prerrequisitos,
                estadoSeriacion);
    }
}
