package com.example.PanelAdministrativo.config;

import com.example.PanelAdministrativo.model.*;
import com.example.PanelAdministrativo.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Component
@Order(2) // Se ejecuta después de AdminInitializer
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final CarreraRepository carreraRepository;
    private final PlanEstudioRepository planEstudioRepository;
    private final MateriaRepository materiaRepository;
    private final PlanMateriaRepository planMateriaRepository;
    private final MaestroRepository maestroRepository;
    private final PeriodoEscolarRepository periodoEscolarRepository;
    private final ClaseRepository claseRepository;
    private final HorarioClaseRepository horarioClaseRepository;
    private final AlumnoRepository alumnoRepository;
    private final PagoRepository pagoRepository;
    private final InscripcionRepository inscripcionRepository;
    private final AvisoRepository avisoRepository;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DataInitializer(CarreraRepository carreraRepository,
                           PlanEstudioRepository planEstudioRepository,
                           MateriaRepository materiaRepository,
                           PlanMateriaRepository planMateriaRepository,
                           MaestroRepository maestroRepository,
                           PeriodoEscolarRepository periodoEscolarRepository,
                           ClaseRepository claseRepository,
                           HorarioClaseRepository horarioClaseRepository,
                           AlumnoRepository alumnoRepository,
                           PagoRepository pagoRepository,
                           InscripcionRepository inscripcionRepository,
                           AvisoRepository avisoRepository) {
        this.carreraRepository = carreraRepository;
        this.planEstudioRepository = planEstudioRepository;
        this.materiaRepository = materiaRepository;
        this.planMateriaRepository = planMateriaRepository;
        this.maestroRepository = maestroRepository;
        this.periodoEscolarRepository = periodoEscolarRepository;
        this.claseRepository = claseRepository;
        this.horarioClaseRepository = horarioClaseRepository;
        this.alumnoRepository = alumnoRepository;
        this.pagoRepository = pagoRepository;
        this.inscripcionRepository = inscripcionRepository;
        this.avisoRepository = avisoRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // Verificación idempotente: si ya existe el alumno base o materias, no vuelve a poblar
        if (alumnoRepository.findByMatricula("0021000099").isPresent() || materiaRepository.count() > 0) {
            log.info("DataInitializer: Datos iniciales ya existen en la BD. Omitiendo carga.");
            return;
        }

        log.info("DataInitializer: Iniciando población completa de base de datos...");

        // 1. CARRERA Y PLAN DE ESTUDIOS
        Carrera carreraISW = carreraRepository.save(
                new Carrera(null, "10", "Ingeniería en Software")
        );

        PlanEstudio planISW = planEstudioRepository.save(
                new PlanEstudio(null, "ISW-2020", LocalDate.of(2020, 8, 15), true, carreraISW)
        );

        // 2. MATERIAS (9 materias con seriación / prerrequisitos)
        Materia prog1 = crearMateria("Programación I", "ISW-101",
                "Fundamentos de lógica algorítmica y programación estructurada.", 8);
        Materia mateDisc = crearMateria("Matemáticas Discretas", "ISW-102",
                "Lógica proposicional, teoría de conjuntos, grafos y relaciones.", 6);
        Materia bd1 = crearMateria("Base de Datos I", "ISW-103",
                "Modelado entidad-relación, normalización y lenguaje SQL.", 8);

        Materia estDatos = crearMateria("Estructura de Datos", "ISW-201",
                "Listas, pilas, colas, árboles, tablas hash y complejidad algorítmica.", 8, prog1);
        Materia bd2 = crearMateria("Base de Datos II", "ISW-202",
                "Procedimientos almacenados, transacciones, índices y optimización.", 6, bd1);
        Materia ingReq = crearMateria("Ingeniería de Requisitos", "ISW-203",
                "Elicitación, análisis, especificación IEEE-830 y validación de requisitos.", 6, prog1);

        Materia devWeb = crearMateria("Desarrollo Web Full Stack", "ISW-301",
                "Arquitecturas REST, Spring Boot, seguridad JWT y clientes SPA.", 8, estDatos, bd2);
        Materia arqSoft = crearMateria("Arquitectura de Software", "ISW-302",
                "Patrones arquitectónicos, estilos distribuidos y atributos de calidad.", 8, estDatos, ingReq);
        Materia pruebas = crearMateria("Calidad y Pruebas de Software", "ISW-303",
                "Pruebas unitarias, integración, automatización y métricas de calidad.", 6, ingReq);

        // Asociar materias al plan de estudios
        vincularPlanMateria(planISW, prog1, 1, false);
        vincularPlanMateria(planISW, mateDisc, 1, false);
        vincularPlanMateria(planISW, bd1, 2, false);
        vincularPlanMateria(planISW, estDatos, 3, false);
        vincularPlanMateria(planISW, bd2, 3, false);
        vincularPlanMateria(planISW, ingReq, 4, false);
        vincularPlanMateria(planISW, devWeb, 5, false);
        vincularPlanMateria(planISW, arqSoft, 5, false);
        vincularPlanMateria(planISW, pruebas, 6, true);

        // 3. DOCENTES (EMP-1001 a EMP-1004)
        String passDocenteHash = passwordEncoder.encode("Docente123!");

        Maestro m1 = maestroRepository.save(Maestro.builder()
                .nombre("Roberto")
                .apellidoPaterno("Salazar")
                .apellidoMaterno("Gómez")
                .correo("roberto.salazar@nexus.edu")
                .correoInstitucional("roberto.salazar@itson.edu.mx")
                .contrasena(passDocenteHash)
                .telefono("6441100001")
                .rol(Rol.MAESTRO)
                .numEmpleado("EMP-1001")
                .build());

        Maestro m2 = maestroRepository.save(Maestro.builder()
                .nombre("Elena")
                .apellidoPaterno("Valenzuela")
                .apellidoMaterno("Ruiz")
                .correo("elena.valenzuela@nexus.edu")
                .correoInstitucional("elena.valenzuela@itson.edu.mx")
                .contrasena(passDocenteHash)
                .telefono("6441100002")
                .rol(Rol.MAESTRO)
                .numEmpleado("EMP-1002")
                .build());

        Maestro m3 = maestroRepository.save(Maestro.builder()
                .nombre("Fernando")
                .apellidoPaterno("Castillo")
                .apellidoMaterno("Meza")
                .correo("fernando.castillo@nexus.edu")
                .correoInstitucional("fernando.castillo@itson.edu.mx")
                .contrasena(passDocenteHash)
                .telefono("6441100003")
                .rol(Rol.MAESTRO)
                .numEmpleado("EMP-1003")
                .build());

        Maestro m4 = maestroRepository.save(Maestro.builder()
                .nombre("Patricia")
                .apellidoPaterno("Morales")
                .apellidoMaterno("Soto")
                .correo("patricia.morales@nexus.edu")
                .correoInstitucional("patricia.morales@itson.edu.mx")
                .contrasena(passDocenteHash)
                .telefono("6441100004")
                .rol(Rol.MAESTRO)
                .numEmpleado("EMP-1004")
                .build());

        // 4. PERIODOS ESCOLARES (1 Archivado + 1 Activo con ventana de inscripción abierta)
        LocalDate hoy = LocalDate.now();

        PeriodoEscolar periodoArchivado = periodoEscolarRepository.save(new PeriodoEscolar(
                null,
                "Agosto - Diciembre 2025",
                LocalDate.of(2025, 8, 11),
                LocalDate.of(2025, 12, 12),
                LocalDate.of(2025, 8, 1),
                LocalDate.of(2025, 8, 10),
                false
        ));

        PeriodoEscolar periodoActivo = periodoEscolarRepository.save(new PeriodoEscolar(
                null,
                "Enero - Mayo 2026",
                hoy.minusDays(15),
                hoy.plusMonths(4),
                hoy.minusDays(5),
                hoy.plusDays(30),
                true
        ));

        // 5. CLASES Y HORARIOS L-V
        // 5.1 Clases del periodo archivado (para historial académico)
        Clase clsHistProg1 = crearClase("Programación I - Gpo A", "ISW101-25A", 30, m1, prog1, periodoArchivado);
        agregarHorario(clsHistProg1, Dia.LUNES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-101");
        agregarHorario(clsHistProg1, Dia.MIERCOLES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-101");

        Clase clsHistMate = crearClase("Matemáticas Discretas - Gpo A", "ISW102-25A", 30, m2, mateDisc, periodoArchivado);
        agregarHorario(clsHistMate, Dia.MARTES, LocalTime.of(8, 0), LocalTime.of(9, 30), "AV-204");
        agregarHorario(clsHistMate, Dia.JUEVES, LocalTime.of(8, 0), LocalTime.of(9, 30), "AV-204");

        Clase clsHistBd1 = crearClase("Base de Datos I - Gpo A", "ISW103-25A", 30, m3, bd1, periodoArchivado);
        agregarHorario(clsHistBd1, Dia.LUNES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-103");
        agregarHorario(clsHistBd1, Dia.MIERCOLES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-103");

        Clase clsHistEst = crearClase("Estructura de Datos - Gpo A", "ISW201-25A", 25, m1, estDatos, periodoArchivado);
        agregarHorario(clsHistEst, Dia.MARTES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-102");
        agregarHorario(clsHistEst, Dia.JUEVES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-102");

        Clase clsHistBd2 = crearClase("Base de Datos II - Gpo A", "ISW202-25A", 25, m3, bd2, periodoArchivado);
        agregarHorario(clsHistBd2, Dia.VIERNES, LocalTime.of(9, 0), LocalTime.of(12, 0), "LV-104");

        Clase clsHistReq = crearClase("Ingeniería de Requisitos - Gpo A", "ISW203-25A", 25, m4, ingReq, periodoArchivado);
        agregarHorario(clsHistReq, Dia.LUNES, LocalTime.of(12, 0), LocalTime.of(13, 30), "AV-105");
        agregarHorario(clsHistReq, Dia.MIERCOLES, LocalTime.of(12, 0), LocalTime.of(13, 30), "AV-105");

        // 5.2 Clases del periodo ACTIVO (oferta disponible para inscripción)
        Clase clsActProg1 = crearClase("Programación I - Gpo A", "ISW101-A", 30, m1, prog1, periodoActivo);
        agregarHorario(clsActProg1, Dia.LUNES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-101");
        agregarHorario(clsActProg1, Dia.MIERCOLES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-101");

        Clase clsActBd1 = crearClase("Base de Datos I - Gpo A", "ISW103-A", 30, m3, bd1, periodoActivo);
        agregarHorario(clsActBd1, Dia.MARTES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-103");
        agregarHorario(clsActBd1, Dia.JUEVES, LocalTime.of(8, 0), LocalTime.of(9, 30), "LV-103");

        // PAR DE CLASES CON EMPALME INTENCIONAL (Lunes y Miércoles 10:00 - 11:30)
        Clase clsActWeb = crearClase("Desarrollo Web Full Stack - Gpo A", "ISW301-A", 25, m1, devWeb, periodoActivo);
        agregarHorario(clsActWeb, Dia.LUNES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-201");
        agregarHorario(clsActWeb, Dia.MIERCOLES, LocalTime.of(10, 0), LocalTime.of(11, 30), "LV-201");

        Clase clsActArq = crearClase("Arquitectura de Software - Gpo A", "ISW302-A", 25, m2, arqSoft, periodoActivo);
        agregarHorario(clsActArq, Dia.LUNES, LocalTime.of(10, 0), LocalTime.of(11, 30), "AV-301");
        agregarHorario(clsActArq, Dia.MIERCOLES, LocalTime.of(10, 0), LocalTime.of(11, 30), "AV-301");

        // Grupo alterno de Arquitectura SIN empalme (Martes y Jueves 10:00 - 11:30)
        Clase clsActArqB = crearClase("Arquitectura de Software - Gpo B", "ISW302-B", 25, m2, arqSoft, periodoActivo);
        agregarHorario(clsActArqB, Dia.MARTES, LocalTime.of(10, 0), LocalTime.of(11, 30), "AV-302");
        agregarHorario(clsActArqB, Dia.JUEVES, LocalTime.of(10, 0), LocalTime.of(11, 30), "AV-302");

        Clase clsActPruebas = crearClase("Calidad y Pruebas de Software - Gpo A", "ISW303-A", 20, m4, pruebas, periodoActivo);
        agregarHorario(clsActPruebas, Dia.VIERNES, LocalTime.of(10, 0), LocalTime.of(13, 0), "LV-202");

        // 6. ALUMNOS (contraseña "123456" encriptada)
        String passAlumnoHash = passwordEncoder.encode("123456");

        // Alumno 1: Pago APROBADO + Historial completo para cursar materias de 5to/6to semestre
        Alumno alumnoAprobado = alumnoRepository.save(Alumno.builder()
                .nombre("Valeria")
                .apellidoPaterno("Méndez")
                .apellidoMaterno("López")
                .correo("valeria.mendez@potros.itson.edu.mx")
                .correoInstitucional("valeria.mendez@potros.itson.edu.mx")
                .contrasena(passAlumnoHash)
                .telefono("6441234567")
                .rol(Rol.ALUMNO)
                .matricula("0021000099")
                .carrera(carreraISW)
                .build());

        // Alumno 2: Pago PENDIENTE (para probar bloqueo de carga académica por adeudo)
        Alumno alumnoPendiente = alumnoRepository.save(Alumno.builder()
                .nombre("Carlos")
                .apellidoPaterno("Ramírez")
                .apellidoMaterno("Torres")
                .correo("carlos.ramirez@potros.itson.edu.mx")
                .correoInstitucional("carlos.ramirez@potros.itson.edu.mx")
                .contrasena(passAlumnoHash)
                .telefono("6441234568")
                .rol(Rol.ALUMNO)
                .matricula("0021000100")
                .carrera(carreraISW)
                .build());

        // Alumno 3: Pago APROBADO sin historial previo (para probar validación de prerrequisitos)
        Alumno alumnoNuevo = alumnoRepository.save(Alumno.builder()
                .nombre("Sofía")
                .apellidoPaterno("Navarro")
                .apellidoMaterno("Cota")
                .correo("sofia.navarro@potros.itson.edu.mx")
                .correoInstitucional("sofia.navarro@potros.itson.edu.mx")
                .contrasena(passAlumnoHash)
                .telefono("6441234569")
                .rol(Rol.ALUMNO)
                .matricula("0021000101")
                .carrera(carreraISW)
                .build());

        // 7. PAGOS (Aprobados y Pendiente)
        pagoRepository.save(new Pago(
                null, "FOL-2025-0099", new BigDecimal("4500.00"), MetodoPago.TRANSFERENCIA_SPEI,
                "Inscripción Semestral Ago-Dic 2025", LocalDateTime.of(2025, 8, 5, 10, 30),
                EstadoPago.APROBADO, alumnoAprobado, periodoArchivado
        ));

        pagoRepository.save(new Pago(
                null, "FOL-2026-0099", new BigDecimal("4800.00"), MetodoPago.TARJETA_DEBITO,
                "Inscripción Semestral Ene-May 2026", LocalDateTime.now().minusDays(3),
                EstadoPago.APROBADO, alumnoAprobado, periodoActivo
        ));

        pagoRepository.save(new Pago(
                null, "FOL-2026-0100", new BigDecimal("4800.00"), MetodoPago.DEPOSITO_BANCARIO,
                "Inscripción Semestral Ene-May 2026", LocalDateTime.now().minusDays(1),
                EstadoPago.PENDIENTE, alumnoPendiente, periodoActivo
        ));

        pagoRepository.save(new Pago(
                null, "FOL-2026-0101", new BigDecimal("4800.00"), MetodoPago.TRANSFERENCIA_SPEI,
                "Inscripción Primer Ingreso Ene-May 2026", LocalDateTime.now().minusDays(2),
                EstadoPago.APROBADO, alumnoNuevo, periodoActivo
        ));

        // 8. HISTORIAL ACADÉMICO CON CALIFICACIONES (Periodo Archivado)
        LocalDateTime fechaHist = LocalDateTime.of(2025, 8, 8, 12, 0);
        crearInscripcion(alumnoAprobado, clsHistProg1, fechaHist, 9.5f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoAprobado, clsHistMate, fechaHist, 8.8f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoAprobado, clsHistBd1, fechaHist, 9.2f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoAprobado, clsHistEst, fechaHist, 9.0f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoAprobado, clsHistBd2, fechaHist, 8.7f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoAprobado, clsHistReq, fechaHist, 9.4f, EstadoInscripcion.APROBADA);

        // Historial parcial para alumnoPendiente
        crearInscripcion(alumnoPendiente, clsHistProg1, fechaHist, 8.0f, EstadoInscripcion.APROBADA);
        crearInscripcion(alumnoPendiente, clsHistBd1, fechaHist, 7.5f, EstadoInscripcion.APROBADA);

        // 9. AVISOS INSTITUCIONALES INICIALES
        if (avisoRepository.count() == 0) {
            Aviso aviso1 = new Aviso();
            aviso1.setTitulo("Apertura de Carga Académica Enero - Mayo 2026");
            aviso1.setContenido("Ya se encuentra habilitado el periodo de inscripción en línea. Verifica que tu pago esté aprobado y revisa la seriación de tus materias.");
            aviso1.setPrioridad("ALTA");
            aviso1.setDestinatarios("ALUMNOS");
            aviso1.setFechaCreacion(LocalDateTime.now().minusDays(2));
            aviso1.setCantidadDestinatarios(3);
            avisoRepository.save(aviso1);

            Aviso aviso2 = new Aviso();
            aviso2.setTitulo("Actualización de Actas y Horarios Docentes");
            aviso2.setContenido("Se recuerda al personal docente verificar sus aulas asignadas para el semestre Enero - Mayo 2026.");
            aviso2.setPrioridad("MEDIA");
            aviso2.setDestinatarios("MAESTROS");
            aviso2.setFechaCreacion(LocalDateTime.now().minusDays(1));
            aviso2.setCantidadDestinatarios(4);
            avisoRepository.save(aviso2);
        }

        log.info("DataInitializer: Carga completada exitosamente.");
        log.info("  -> Alumno listo (pago APROBADO + historial): matrícula 0021000099 / pass: 123456");
        log.info("  -> Alumno con adeudo (pago PENDIENTE):       matrícula 0021000100 / pass: 123456");
        log.info("  -> Alumno nuevo ingreso (sin historial):     matrícula 0021000101 / pass: 123456");
        log.info("  -> Docentes: EMP-1001 a EMP-1004 / pass: Docente123!");
    }

    private Materia crearMateria(String nombre, String clave, String descripcion, int creditos, Materia... reqs) {
        Materia m = new Materia(null, nombre, clave, descripcion, creditos);
        for (Materia req : reqs) {
            m.agregarPrerrequisito(req);
        }
        return materiaRepository.save(m);
    }

    private void vincularPlanMateria(PlanEstudio plan, Materia materia, int semestre, boolean optativa) {
        planMateriaRepository.save(new PlanMateria(null, semestre, optativa, plan, materia));
    }

    private Clase crearClase(String nombre, String clave, int cupo, Maestro maestro, Materia materia, PeriodoEscolar periodo) {
        return claseRepository.save(new Clase(null, nombre, clave, cupo, maestro, materia, periodo, null));
    }

    private void agregarHorario(Clase clase, Dia dia, LocalTime entrada, LocalTime salida, String aula) {
        horarioClaseRepository.save(new HorarioClase(null, entrada, salida, dia, aula, clase));
    }

    private void crearInscripcion(Alumno alumno, Clase clase, LocalDateTime fecha, float calificacion, EstadoInscripcion estado) {
        Inscripcion ins = new Inscripcion(null, fecha, calificacion, estado, clase);
        ins.setAlumno(alumno);
        inscripcionRepository.save(ins);
    }
}