package com.example.PanelAdministrativo.service;
import com.example.PanelAdministrativo.dto.EstadisticasAdminDTO;
import com.example.PanelAdministrativo.dto.ClaseGestionDTO;
import com.example.PanelAdministrativo.dto.GrupoFormDTO;
import com.example.PanelAdministrativo.dto.HorarioFormDTO;
import com.example.PanelAdministrativo.dto.MateriaCupoDTO;
import com.example.PanelAdministrativo.dto.MateriaFormDTO;
import com.example.PanelAdministrativo.model.Clase;
import com.example.PanelAdministrativo.model.Carrera;
import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.model.HorarioClase;
import com.example.PanelAdministrativo.model.Maestro;
import com.example.PanelAdministrativo.model.Materia;
import com.example.PanelAdministrativo.model.PeriodoEscolar;
import com.example.PanelAdministrativo.model.PlanEstudio;
import com.example.PanelAdministrativo.model.PlanMateria;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.HorarioClaseRepository;
import com.example.PanelAdministrativo.repository.InscripcionRepository;
import com.example.PanelAdministrativo.repository.MaestroRepository;
import com.example.PanelAdministrativo.repository.MateriaRepository;
import com.example.PanelAdministrativo.repository.PeriodoEscolarRepository;
import com.example.PanelAdministrativo.repository.PlanEstudioRepository;
import com.example.PanelAdministrativo.repository.PlanMateriaRepository;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.Collectors;

@Service
public class MateriaService {

    private static final int CREDITOS_MIN = 1;
    private static final int CREDITOS_MAX = 16;
    private static final int SEMESTRE_MIN = 1;
    private static final int SEMESTRE_MAX = 12;

    /**
     * Bloque de horario ya existente o propuesto, usado para detectar empalmes de docente y aula.
     */
    private record BloqueHorario(String grupo, Long docenteId, String aula, HorarioClase horario) {
    }

    @Autowired
    private MateriaRepository materiaRepository;

    @Autowired
    private ClaseRepository claseRepository;

    @Autowired
    private PeriodoEscolarRepository periodoEscolarRepository;

    @Autowired
    private MaestroRepository maestroRepository;

    @Autowired
    private PlanEstudioRepository planEstudioRepository;

    @Autowired
    private PlanMateriaRepository planMateriaRepository;

    @Autowired
    private HorarioClaseRepository horarioClaseRepository;

    @Autowired
    private InscripcionRepository inscripcionRepository;

    public List<Materia> obtenerTodas() {
        return materiaRepository.findAll();
    }

    public Optional<Materia> obtenerPorId(Long id) {
        return materiaRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<PeriodoEscolar> obtenerPeriodoActivo() {
        return periodoEscolarRepository.findByActivoTrue();
    }

    @Transactional(readOnly = true)
    public List<Maestro> obtenerDocentes() {
        return maestroRepository.findAll().stream()
                .sorted(Comparator.comparing(Maestro::getApellidoPaterno,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PlanEstudio> obtenerPlanesActivos() {
        return planEstudioRepository.findByActivoTrueOrderByClaveAsc();
    }

    @Transactional(readOnly = true)
    public List<Materia> obtenerMateriasParaPrerrequisitos(Long materiaId) {
        return materiaRepository.findAllByOrderByClaveAsc().stream()
                .filter(materia -> !Objects.equals(materia.getId(), materiaId))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public MateriaFormDTO obtenerFormularioEdicion(Long materiaId) {
        Materia materia = materiaRepository.findById(materiaId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la materia solicitada."));

        MateriaFormDTO form = new MateriaFormDTO();
        form.setId(materia.getId());
        form.setNombre(materia.getNombre());
        form.setClave(materia.getClave());
        form.setDescripcion(materia.getDescripcion());
        form.setCreditos(materia.getCreditos());
        form.setPrerrequisitoIds(materia.getPrerrequisitos().stream()
                .map(Materia::getId)
                .collect(Collectors.toList()));

        planMateriaRepository.findByMateria_Id(materiaId).stream().findFirst().ifPresent(plan -> {
            form.setPlanEstudioId(plan.getPlanEstudio() == null ? null : plan.getPlanEstudio().getId());
            form.setSemestreSugerido(plan.getSemestreSugerido());
            form.setEsOptativa(plan.isEsOptativa());
        });

        periodoEscolarRepository.findByActivoTrue().ifPresent(periodo ->
                claseRepository.findByPeriodoEscolar_Id(periodo.getId()).stream()
                        .filter(clase -> clase.getMateria() != null
                                && Objects.equals(clase.getMateria().getId(), materiaId))
                        .sorted(Comparator.comparing(Clase::getClave,
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                        .forEach(clase -> form.getGrupos().add(convertirGrupoForm(clase))));

        return form;
    }

    @Transactional(readOnly = true)
    public List<ClaseGestionDTO> obtenerClasesParaGestion() {
        Optional<PeriodoEscolar> periodoActivo = periodoEscolarRepository.findByActivoTrue();
        if (periodoActivo.isEmpty()) {
            return List.of();
        }

        return claseRepository.findByPeriodoEscolar_Id(periodoActivo.get().getId()).stream()
                .map(this::convertirClaseGestion)
                .sorted(Comparator.comparing(ClaseGestionDTO::getMateriaClave,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(ClaseGestionDTO::getNrc,
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .collect(Collectors.toList());
    }

    @Transactional
    public void crearMateria(MateriaFormDTO form) {
        PeriodoEscolar periodo = periodoEscolarRepository.findByActivoTrue()
                .orElseThrow(() -> new BusinessRuleException("No hay un periodo escolar activo para abrir el grupo."));
        List<GrupoFormDTO> grupos = validarFormulario(form, null, periodo);

        Materia materia = new Materia(null, form.getNombre(), form.getClave(),
                limpiarDescripcion(form.getDescripcion()), form.getCreditos());
        materia.setPrerrequisitos(resolverPrerrequisitos(form.getPrerrequisitoIds(), null));
        materiaRepository.save(materia);

        asignarPlan(materia, form);
        guardarGrupos(materia, periodo, grupos);
    }

    @Transactional
    public List<String> actualizarMateria(Long materiaId, MateriaFormDTO form) {
        Materia materia = materiaRepository.findById(materiaId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la materia solicitada."));
        PeriodoEscolar periodo = periodoEscolarRepository.findByActivoTrue()
                .orElseThrow(() -> new BusinessRuleException("No hay un periodo escolar activo para modificar la oferta."));
        List<GrupoFormDTO> grupos = validarFormulario(form, materiaId, periodo);

        materia.setNombre(form.getNombre());
        materia.setClave(form.getClave());
        materia.setDescripcion(limpiarDescripcion(form.getDescripcion()));
        materia.setCreditos(form.getCreditos());
        materia.setPrerrequisitos(resolverPrerrequisitos(form.getPrerrequisitoIds(), materiaId));
        materiaRepository.save(materia);

        asignarPlan(materia, form);
        return guardarGrupos(materia, periodo, grupos);
    }

    /**
     * Elimina un grupo y sus horarios. Se bloquea si el grupo tiene inscripciones de cualquier estado,
     * porque el historial del alumno depende de él.
     */
    @Transactional
    public void eliminarGrupo(Long claseId) {
        Clase clase = claseRepository.findById(claseId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el grupo solicitado."));

        long inscripciones = inscripcionRepository.countByClase_Id(claseId);
        if (inscripciones > 0) {
            throw new BusinessRuleException("No se puede eliminar el grupo " + clase.getClave()
                    + " porque tiene " + inscripciones + " inscripción(es) registrada(s).");
        }

        horarioClaseRepository.deleteByClase_Id(claseId);
        claseRepository.delete(clase);
    }

    /**
     * Elimina una materia. Se bloquea si tiene grupos o si otra materia la requiere como prerrequisito.
     */
    @Transactional
    public void eliminarMateria(Long materiaId) {
        Materia materia = materiaRepository.findById(materiaId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la materia solicitada."));

        long grupos = claseRepository.countByMateria_Id(materiaId);
        if (grupos > 0) {
            throw new BusinessRuleException("No se puede eliminar la materia " + materia.getClave()
                    + " porque tiene " + grupos + " grupo(s) registrado(s). Elimina primero sus grupos.");
        }

        for (Materia otra : materiaRepository.findAll()) {
            if (!Objects.equals(otra.getId(), materiaId) && otra.getPrerrequisitos().contains(materia)) {
                throw new BusinessRuleException("No se puede eliminar la materia " + materia.getClave()
                        + " porque " + otra.getClave() + " la requiere como prerrequisito.");
            }
        }

        planMateriaRepository.deleteAll(planMateriaRepository.findByMateria_Id(materiaId));
        materiaRepository.delete(materia);
    }

    @Transactional
    public void actualizarCupo(Long claseId, int nuevoCupo) {
        if (nuevoCupo < 1) {
            throw new BusinessRuleException("El cupo máximo debe ser mayor que cero.");
        }

        Clase clase = obtenerClaseDelPeriodoActivo(claseId);
        int inscritos = contarInscritosActivos(clase);
        if (nuevoCupo < inscritos) {
            throw new BusinessRuleException("El cupo no puede ser menor que los " + inscritos + " alumnos inscritos.");
        }

        clase.setCupoMaximo(nuevoCupo);
        claseRepository.save(clase);
    }

    @Transactional
    public void actualizarDocente(Long claseId, Long docenteId) {
        Clase clase = obtenerClaseDelPeriodoActivo(claseId);
        clase.setMaestro(buscarDocente(docenteId));
        claseRepository.save(clase);
    }

    private List<GrupoFormDTO> validarFormulario(MateriaFormDTO form, Long materiaId, PeriodoEscolar periodo) {
        form.setNombre(limpiarObligatorio(form.getNombre(), "El nombre de la materia es obligatorio."));
        form.setClave(limpiarObligatorio(form.getClave(), "La clave de la materia es obligatoria."));

        if (form.getCreditos() == null || form.getCreditos() < CREDITOS_MIN || form.getCreditos() > CREDITOS_MAX) {
            throw new BusinessRuleException("Los créditos deben estar entre 1 y 16.");
        }

        boolean claveDuplicada = materiaId == null
                ? materiaRepository.existsByClaveIgnoreCase(form.getClave())
                : materiaRepository.existsByClaveIgnoreCaseAndIdNot(form.getClave(), materiaId);
        if (claveDuplicada) {
            throw new BusinessRuleException("Ya existe una materia con esa clave.");
        }

        validarPlan(form);

        List<GrupoFormDTO> grupos = form.getGrupos().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (grupos.isEmpty()) {
            throw new BusinessRuleException("Debes agregar al menos un grupo.");
        }

        validarGrupos(grupos, materiaId, periodo);
        return grupos;
    }

    private void validarPlan(MateriaFormDTO form) {
        if (form.getPlanEstudioId() == null) {
            throw new BusinessRuleException("El plan de estudios es obligatorio.");
        }
        if (planEstudioRepository.findById(form.getPlanEstudioId()).filter(PlanEstudio::isActivo).isEmpty()) {
            throw new BusinessRuleException("El plan de estudios seleccionado no está disponible.");
        }
        if (form.getSemestreSugerido() == null
                || form.getSemestreSugerido() < SEMESTRE_MIN || form.getSemestreSugerido() > SEMESTRE_MAX) {
            throw new BusinessRuleException("El semestre sugerido debe estar entre 1 y 12.");
        }
    }

    private void validarGrupos(List<GrupoFormDTO> grupos, Long materiaId, PeriodoEscolar periodo) {
        Set<String> nrcsEnFormulario = new HashSet<>();

        for (GrupoFormDTO grupo : grupos) {
            String nrc = limpiarObligatorio(grupo.getNrc(), "El NRC de cada grupo es obligatorio.");
            grupo.setNrc(nrc);
            if (!nrcsEnFormulario.add(nrc.toLowerCase(Locale.ROOT))) {
                throw new BusinessRuleException("El NRC " + nrc + " está repetido en el formulario.");
            }

            Clase existente = null;
            if (grupo.getClaseId() != null) {
                existente = claseRepository.findById(grupo.getClaseId())
                        .orElseThrow(() -> new ResourceNotFoundException("No se encontró un grupo solicitado."));
                if (!perteneceAMateriaYPeriodo(existente, materiaId, periodo)) {
                    throw new ResourceNotFoundException("El grupo " + nrc + " no pertenece a esta materia en el periodo activo.");
                }
            }

            boolean nrcOcupado = existente == null
                    ? claseRepository.existsByClaveIgnoreCase(nrc)
                    : claseRepository.existsByClaveIgnoreCaseAndIdNot(nrc, existente.getId());
            if (nrcOcupado) {
                throw new BusinessRuleException("Ya existe un grupo con el NRC " + nrc + ".");
            }

            if (grupo.getCupoMaximo() == null || grupo.getCupoMaximo() < 1) {
                throw new BusinessRuleException("El cupo máximo del grupo " + nrc + " debe ser mayor que cero.");
            }
            if (existente != null) {
                int inscritos = contarInscritosActivos(existente);
                if (grupo.getCupoMaximo() < inscritos) {
                    throw new BusinessRuleException("El cupo del grupo " + nrc + " no puede ser menor que los "
                            + inscritos + " alumnos inscritos.");
                }
            }

            buscarDocente(grupo.getDocenteId());
            validarHorarios(grupo);
        }

        validarEmpalmes(grupos, periodo);
    }

    private void validarHorarios(GrupoFormDTO grupo) {
        List<HorarioFormDTO> horarios = grupo.getHorarios().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        grupo.setHorarios(horarios);

        if (horarios.isEmpty()) {
            throw new BusinessRuleException("El grupo " + grupo.getNrc() + " necesita al menos un horario.");
        }

        for (HorarioFormDTO horario : horarios) {
            if (horario.getDia() == null || horario.getHoraEntrada() == null || horario.getHoraSalida() == null) {
                throw new BusinessRuleException("Completa día, hora de entrada y hora de salida en el grupo " + grupo.getNrc() + ".");
            }
            if (!horario.getHoraEntrada().isBefore(horario.getHoraSalida())) {
                throw new BusinessRuleException("La hora de entrada debe ser anterior a la de salida en el grupo " + grupo.getNrc() + ".");
            }
            horario.setAula(limpiarObligatorio(horario.getAula(),
                    "El aula es obligatoria en el grupo " + grupo.getNrc() + "."));
        }
    }

    private void validarEmpalmes(List<GrupoFormDTO> grupos, PeriodoEscolar periodo) {
        Set<Long> clasesEnFormulario = grupos.stream()
                .map(GrupoFormDTO::getClaseId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        List<BloqueHorario> existentes = horarioClaseRepository.findByClase_PeriodoEscolar_Id(periodo.getId()).stream()
                .filter(horario -> horario.getClase() != null
                        && !clasesEnFormulario.contains(horario.getClase().getId()))
                .map(horario -> new BloqueHorario(
                        horario.getClase().getClave(),
                        horario.getClase().getMaestro() == null ? null : horario.getClase().getMaestro().getId(),
                        horario.getAula(),
                        horario))
                .collect(Collectors.toList());

        List<BloqueHorario> propuestos = new ArrayList<>();
        for (GrupoFormDTO grupo : grupos) {
            for (HorarioFormDTO horarioForm : grupo.getHorarios()) {
                HorarioClase horario = new HorarioClase(null, horarioForm.getHoraEntrada(),
                        horarioForm.getHoraSalida(), horarioForm.getDia(), horarioForm.getAula(), null);
                BloqueHorario bloque = new BloqueHorario(grupo.getNrc(), grupo.getDocenteId(),
                        horarioForm.getAula(), horario);

                for (BloqueHorario otro : existentes) {
                    verificarEmpalme(bloque, otro);
                }
                for (BloqueHorario otro : propuestos) {
                    verificarEmpalme(bloque, otro);
                }
                propuestos.add(bloque);
            }
        }
    }

    private void verificarEmpalme(BloqueHorario nuevo, BloqueHorario otro) {
        if (!nuevo.horario().seEmpalmaCon(otro.horario())) {
            return;
        }
        if (nuevo.docenteId() != null && nuevo.docenteId().equals(otro.docenteId())) {
            throw new BusinessRuleException("El docente del grupo " + nuevo.grupo() + " empalma con el grupo "
                    + otro.grupo() + " (" + describirHorario(otro.horario()) + ").");
        }
        if (nuevo.aula() != null && otro.aula() != null
                && nuevo.aula().trim().equalsIgnoreCase(otro.aula().trim())) {
            throw new BusinessRuleException("El aula " + nuevo.aula().trim() + " ya está ocupada por el grupo "
                    + otro.grupo() + " (" + describirHorario(otro.horario()) + ").");
        }
    }

    private String describirHorario(HorarioClase horario) {
        return horario.getDias().name() + " " + horario.getHoraEntrada() + "-" + horario.getHoraSalida();
    }

    /**
     * Guarda los grupos del formulario y devuelve advertencias para los grupos con alumnos inscritos
     * cuyos horarios cambiaron.
     */
    private List<String> guardarGrupos(Materia materia, PeriodoEscolar periodo, List<GrupoFormDTO> grupos) {
        List<String> advertencias = new ArrayList<>();

        for (GrupoFormDTO grupo : grupos) {
            Maestro docente = buscarDocente(grupo.getDocenteId());
            Clase clase;

            if (grupo.getClaseId() == null) {
                clase = claseRepository.save(new Clase(null, "Grupo " + grupo.getNrc(), grupo.getNrc(),
                        grupo.getCupoMaximo(), docente, materia, periodo, new ArrayList<>()));
            } else {
                clase = claseRepository.findById(grupo.getClaseId())
                        .orElseThrow(() -> new ResourceNotFoundException("No se encontró el grupo solicitado."));

                List<String> firmasAnteriores = clase.getHorarios().stream()
                        .map(this::firmaHorarioEntidad)
                        .sorted()
                        .toList();
                List<String> firmasNuevas = grupo.getHorarios().stream()
                        .map(this::firmaHorarioForm)
                        .sorted()
                        .toList();
                int inscritos = contarInscritosActivos(clase);
                if (!firmasAnteriores.equals(firmasNuevas) && inscritos > 0) {
                    advertencias.add("El grupo " + grupo.getNrc() + " tiene " + inscritos
                            + " alumnos inscritos y cambió sus horarios; revisa que no les generen empalmes.");
                }

                horarioClaseRepository.deleteByClase_Id(clase.getId());
                clase.setNombre("Grupo " + grupo.getNrc());
                clase.setClave(grupo.getNrc());
                clase.setCupoMaximo(grupo.getCupoMaximo());
                clase.setMaestro(docente);
                clase.setHorarios(new ArrayList<>());
                clase = claseRepository.save(clase);
            }

            for (HorarioFormDTO horarioForm : grupo.getHorarios()) {
                horarioClaseRepository.save(new HorarioClase(null, horarioForm.getHoraEntrada(),
                        horarioForm.getHoraSalida(), horarioForm.getDia(), horarioForm.getAula(), clase));
            }
        }
        return advertencias;
    }

    private String firmaHorarioEntidad(HorarioClase horario) {
        return firmaHorario(horario.getDias() == null ? null : horario.getDias().name(),
                horario.getHoraEntrada(), horario.getHoraSalida(), horario.getAula());
    }

    private String firmaHorarioForm(HorarioFormDTO horario) {
        return firmaHorario(horario.getDia() == null ? null : horario.getDia().name(),
                horario.getHoraEntrada(), horario.getHoraSalida(), horario.getAula());
    }

    private String firmaHorario(String dia, LocalTime entrada, LocalTime salida, String aula) {
        return dia + "|" + entrada + "|" + salida + "|" + (aula == null ? "" : aula.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Asigna la materia al plan elegido. Si ya estaba en ese plan, actualiza semestre y optatividad;
     * si no, agrega una nueva asignación. Nunca elimina asignaciones de otros planes.
     */
    private void asignarPlan(Materia materia, MateriaFormDTO form) {
        PlanEstudio plan = planEstudioRepository.findById(form.getPlanEstudioId())
                .orElseThrow(() -> new BusinessRuleException("El plan de estudios seleccionado no existe."));

        PlanMateria asignacion = planMateriaRepository.findByMateria_Id(materia.getId()).stream()
                .filter(pm -> pm.getPlanEstudio() != null
                        && Objects.equals(pm.getPlanEstudio().getId(), plan.getId()))
                .findFirst()
                .orElseGet(() -> new PlanMateria(null, 0, false, plan, materia));

        asignacion.setSemestreSugerido(form.getSemestreSugerido());
        asignacion.setEsOptativa(form.isEsOptativa());
        planMateriaRepository.save(asignacion);
    }

    private List<Materia> resolverPrerrequisitos(List<Long> ids, Long materiaId) {
        List<Materia> prerrequisitos = new ArrayList<>();
        if (ids == null) {
            return prerrequisitos;
        }

        for (Long id : ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList())) {
            if (materiaId != null && id.equals(materiaId)) {
                throw new BusinessRuleException("Una materia no puede ser prerrequisito de sí misma.");
            }
            Materia prerrequisito = materiaRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Alguna materia prerrequisito no existe."));
            if (materiaId != null && alcanzaMateria(prerrequisito, materiaId)) {
                throw new BusinessRuleException("El prerrequisito " + prerrequisito.getClave()
                        + " crearía un ciclo de seriación.");
            }
            prerrequisitos.add(prerrequisito);
        }
        return prerrequisitos;
    }

    /**
     * Indica si, siguiendo los prerrequisitos desde {@code origen}, se llega a la materia {@code objetivoId}.
     */
    private boolean alcanzaMateria(Materia origen, Long objetivoId) {
        Deque<Materia> pendientes = new ArrayDeque<>();
        Set<Long> visitados = new HashSet<>();
        pendientes.push(origen);

        while (!pendientes.isEmpty()) {
            Materia actual = pendientes.pop();
            if (Objects.equals(actual.getId(), objetivoId)) {
                return true;
            }
            if (!visitados.add(actual.getId())) {
                continue;
            }
            pendientes.addAll(actual.getPrerrequisitos());
        }
        return false;
    }

    private boolean perteneceAMateriaYPeriodo(Clase clase, Long materiaId, PeriodoEscolar periodo) {
        return clase.getMateria() != null
                && Objects.equals(clase.getMateria().getId(), materiaId)
                && clase.getPeriodoEscolar() != null
                && Objects.equals(clase.getPeriodoEscolar().getId(), periodo.getId());
    }

    private GrupoFormDTO convertirGrupoForm(Clase clase) {
        GrupoFormDTO grupo = new GrupoFormDTO();
        grupo.setClaseId(clase.getId());
        grupo.setNrc(clase.getClave());
        grupo.setDocenteId(clase.getMaestro() == null ? null : clase.getMaestro().getId());
        grupo.setCupoMaximo(clase.getCupoMaximo());
        grupo.setHorarios(clase.getHorarios().stream()
                .map(this::convertirHorarioForm)
                .collect(Collectors.toCollection(ArrayList::new)));
        return grupo;
    }

    private HorarioFormDTO convertirHorarioForm(HorarioClase horario) {
        HorarioFormDTO form = new HorarioFormDTO();
        form.setDia(horario.getDias());
        form.setHoraEntrada(horario.getHoraEntrada());
        form.setHoraSalida(horario.getHoraSalida());
        form.setAula(horario.getAula());
        return form;
    }

    private ClaseGestionDTO convertirClaseGestion(Clase clase) {
        Materia materia = clase.getMateria();
        int ocupados = contarInscritosActivos(clase);
        int cupoMaximo = clase.getCupoMaximo();
        double porcentaje = cupoMaximo > 0 ? Math.round((double) ocupados / cupoMaximo * 1000.0) / 10.0 : 0.0;
        Maestro docente = clase.getMaestro();

        return new ClaseGestionDTO(
                clase.getId(),
                materia == null ? null : materia.getId(),
                materia == null ? "-" : materia.getClave(),
                materia == null ? clase.getNombre() : materia.getNombre(),
                clase.getClave(),
                docente == null ? null : docente.getId(),
                docente == null ? "Por asignar" : nombreCompleto(docente),
                obtenerCarrera(materia),
                ocupados,
                cupoMaximo,
                Math.max(cupoMaximo - ocupados, 0),
                porcentaje
        );
    }

    private String obtenerCarrera(Materia materia) {
        if (materia == null || materia.getPlanMaterias() == null) {
            return "Sin carrera asignada";
        }
        return materia.getPlanMaterias().stream()
                .map(PlanMateria::getPlanEstudio)
                .filter(Objects::nonNull)
                .map(PlanEstudio::getCarrera)
                .filter(Objects::nonNull)
                .map(Carrera::getNombre)
                .findFirst()
                .orElse("Sin carrera asignada");
    }

    private int contarInscritosActivos(Clase clase) {
        if (clase.getInscripciones() == null) {
            return 0;
        }
        return (int) clase.getInscripciones().stream()
                .filter(inscripcion -> inscripcion.getEstado() != EstadoInscripcion.BAJA)
                .count();
    }

    private Clase obtenerClaseDelPeriodoActivo(Long claseId) {
        Clase clase = claseRepository.findById(claseId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el grupo solicitado."));
        PeriodoEscolar periodo = periodoEscolarRepository.findByActivoTrue()
                .orElseThrow(() -> new BusinessRuleException("No hay un periodo escolar activo."));
        if (clase.getPeriodoEscolar() == null
                || !Objects.equals(clase.getPeriodoEscolar().getId(), periodo.getId())) {
            throw new ResourceNotFoundException("El grupo no pertenece al periodo escolar activo.");
        }
        return clase;
    }

    private Maestro buscarDocente(Long docenteId) {
        if (docenteId == null) {
            return null;
        }
        return maestroRepository.findById(docenteId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el docente seleccionado."));
    }

    private String limpiarObligatorio(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new BusinessRuleException(mensaje);
        }
        return valor.trim();
    }

    private String limpiarDescripcion(String descripcion) {
        return descripcion == null || descripcion.isBlank() ? null : descripcion.trim();
    }

    private String nombreCompleto(Maestro maestro) {
        return Stream.of(maestro.getNombre(), maestro.getApellidoPaterno(), maestro.getApellidoMaterno())
                .filter(parte -> parte != null && !parte.isBlank())
                .collect(Collectors.joining(" "));
    }

    public EstadisticasAdminDTO obtenerEstadisticasAdmin() {
        List<Clase> clases = claseRepository.findAll();

        int totalInscritosReal = 0;
        int totalCapacidad = 0;
        int gruposLlenos = 0;
        int materiasActivas = clases.size();

        for (Clase clase : clases) {
            int cupoMax = clase.getCupoMaximo();
            int disponibles = clase.getCupoDisponible();
            int ocupados = cupoMax - disponibles;

            totalInscritosReal += ocupados;
            totalCapacidad += cupoMax;

            if (ocupados >= cupoMax) {
                gruposLlenos++;
            }
        }

        int metaInscritos = totalCapacidad;
        double porcentajeInscritos = 0.0;
        if (metaInscritos > 0) {
            porcentajeInscritos = Math.round(((double) totalInscritosReal / metaInscritos) * 100.0 * 10.0) / 10.0;
        }

        double ocupacionGlobal = 0.0;
        if (totalCapacidad > 0) {
            ocupacionGlobal = Math.round(((double) totalInscritosReal / totalCapacidad) * 100.0);
        }

        int periodosActivos = (int) periodoEscolarRepository.count();

        return new EstadisticasAdminDTO(
                totalInscritosReal,
                metaInscritos,
                porcentajeInscritos,
                periodosActivos,
                materiasActivas,
                ocupacionGlobal,
                gruposLlenos
        );
    }

    public List<MateriaCupoDTO> obtenerMonitorCuposEnVivo() {
        List<Materia> materias = materiaRepository.findAll();
        List<MateriaCupoDTO> listaDtos = new ArrayList<>();

        for (Materia materia : materias) {
            MateriaCupoDTO dto = new MateriaCupoDTO();
            dto.setId(materia.getId());
            dto.setCodigo("NRC " + materia.getId());
            dto.setNombreMateria(materia.getNombre());

            int cuposOcupados = 0;
            int totalCupos = 0;

            if (materia.getClases() != null) {
                for (Clase clase : materia.getClases()) {
                    int max = clase.getCupoMaximo();
                    int disp = clase.getCupoDisponible();
                    cuposOcupados += (max - disp);
                    totalCupos += max;
                }
            }

            double porcentaje = 0.0;
            if (totalCupos > 0) {
                porcentaje = ((double) cuposOcupados / totalCupos) * 100.0;
            }

            dto.setOcupados(cuposOcupados);
            dto.setTotalCupos(totalCupos);
            dto.setPorcentajeOcupacion(Math.round(porcentaje * 10.0) / 10.0);

            if (cuposOcupados >= totalCupos && totalCupos > 0) {
                dto.setEstado("SATURADA");
                dto.setTextoEstado("¡Saturada!");
                dto.setClaseTextoColor("text-danger");
                dto.setClaseBarraColor("danger");
                dto.setPermiteAbrirGrupo(true);
                dto.setTextoAccionSecundaria("Lista de Espera");
            } else {
                dto.setEstado("DISPONIBLE");
                dto.setTextoEstado("Disponible");
                dto.setClaseTextoColor("text-info");
                dto.setClaseBarraColor("info");
                dto.setPermiteAbrirGrupo(false);
                dto.setTextoAccionSecundaria("Detalle Grupo");
            }

            listaDtos.add(dto);
        }

        return listaDtos;
    }
}
