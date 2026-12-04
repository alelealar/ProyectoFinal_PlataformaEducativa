package com.example.PanelAdministrativo.controller;

import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.model.Clase;
import com.example.PanelAdministrativo.model.Dia;
import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.model.HorarioClase;
import com.example.PanelAdministrativo.model.Inscripcion;
import com.example.PanelAdministrativo.model.Materia;
import com.example.PanelAdministrativo.model.PeriodoEscolar;
import com.example.PanelAdministrativo.model.Rol;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.HorarioClaseRepository;
import com.example.PanelAdministrativo.repository.InscripcionRepository;
import com.example.PanelAdministrativo.repository.MateriaRepository;
import com.example.PanelAdministrativo.repository.PagoRepository;
import com.example.PanelAdministrativo.repository.PeriodoEscolarRepository;
import com.example.PanelAdministrativo.repository.PlanMateriaRepository;
import com.example.PanelAdministrativo.service.CargaAcademicaService;
import com.example.PanelAdministrativo.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración extremo a extremo para los endpoints de carga académica
 * ({@code GET /api/clases} y {@code POST /api/alumnos/me/inscripciones}) verificando
 * seriación, consulta JPA de materias aprobadas, empalmes horarios y respuestas HTTP 409.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:carga_academica_test;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "jwt.secret=ClaveSuperSecretaDePruebasQueTieneAlMenos32Caracteres",
        "jwt.expiracion-ms=3600000"
})
@AutoConfigureMockMvc
class CargaAcademicaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AlumnoRepository alumnoRepository;

    @Autowired
    private PeriodoEscolarRepository periodoEscolarRepository;

    @Autowired
    private MateriaRepository materiaRepository;

    @Autowired
    private ClaseRepository claseRepository;

    @Autowired
    private HorarioClaseRepository horarioClaseRepository;

    @Autowired
    private InscripcionRepository inscripcionRepository;

    @Autowired
    private PagoRepository pagoRepository;

    @Autowired
    private PlanMateriaRepository planMateriaRepository;

    @Autowired
    private CargaAcademicaService cargaAcademicaService;

    private Alumno alumno;
    private String bearerToken;
    private PeriodoEscolar periodoAnterior;
    private PeriodoEscolar periodoActivo;

    @BeforeEach
    void limpiarYPrepararBase() {
        inscripcionRepository.deleteAll();
        pagoRepository.deleteAll();
        horarioClaseRepository.deleteAll();
        claseRepository.deleteAll();
        planMateriaRepository.deleteAll();
        materiaRepository.deleteAll();
        periodoEscolarRepository.deleteAll();
        alumnoRepository.deleteAll();

        alumno = Alumno.builder()
                .nombre("Valeria")
                .apellidoPaterno("Méndez")
                .apellidoMaterno("Test")
                .correo("valeria.test@potros.itson.edu.mx")
                .correoInstitucional("valeria.test@potros.itson.edu.mx")
                .contrasena("$2a$10$hashDePruebaNoUsadoEnJwt")
                .telefono("6441234567")
                .rol(Rol.ALUMNO)
                .matricula("0021000100")
                .build();
        alumno = alumnoRepository.save(alumno);
        bearerToken = "Bearer " + jwtService.generarTokenAlumno(alumno);

        periodoAnterior = periodoEscolarRepository.save(new PeriodoEscolar(
                null, "2025-2",
                LocalDate.of(2025, 8, 15), LocalDate.of(2025, 12, 15),
                LocalDate.of(2025, 8, 1), LocalDate.of(2025, 8, 10),
                false
        ));
        periodoActivo = periodoEscolarRepository.save(new PeriodoEscolar(
                null, "2026-1",
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 5, 30),
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 20),
                true
        ));
    }

    @Test
    void catalogoDevuelvePrerrequisitosYEstadoSeriacionSegunHistorialAprobado() throws Exception {
        Materia poo = materiaRepository.save(new Materia(null, "Programación Orientada a Objetos", "INF-102", "POO", 8));
        Materia basesDatos = materiaRepository.save(new Materia(
                null, "Bases de Datos Avanzadas", "BDD-302", "BDD", 8,
                true, List.of(poo), List.of()
        ));
        Materia redes = materiaRepository.save(new Materia(null, "Redes de Computadoras", "RED-601", "RED", 8));
        Materia seguridad = materiaRepository.save(new Materia(
                null, "Seguridad Informática", "SEG-701", "SEG", 8,
                true, List.of(redes), List.of()
        ));

        Clase clasePooPasada = guardarClaseConHorario(
                "1001", "Grupo 01", poo, periodoAnterior, Dia.LUNES, 8, 0, 10, 0);
        Inscripcion aprobada = new Inscripcion(
                null, LocalDateTime.now().minusMonths(4), 95.0f, EstadoInscripcion.APROBADA, clasePooPasada
        );
        aprobada.setAlumno(alumno);
        inscripcionRepository.save(aprobada);

        guardarClaseConHorario("2001", "Grupo 01", basesDatos, periodoActivo, Dia.LUNES, 10, 0, 12, 0);
        guardarClaseConHorario("3001", "Grupo 01", seguridad, periodoActivo, Dia.MARTES, 10, 0, 12, 0);
        guardarClaseConHorario("4001", "Grupo 01", redes, periodoActivo, Dia.MIERCOLES, 8, 0, 10, 0);

        mockMvc.perform(get("/api/clases").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[?(@.clave=='2001')].estadoSeriacion").value(org.hamcrest.Matchers.contains("CUMPLIDA")))
                .andExpect(jsonPath("$[?(@.clave=='2001')].prerrequisitos[0].nombre").value(org.hamcrest.Matchers.contains("Programación Orientada a Objetos")))
                .andExpect(jsonPath("$[?(@.clave=='2001')].prerrequisitos[0].aprobado").value(org.hamcrest.Matchers.contains(true)))
                .andExpect(jsonPath("$[?(@.clave=='3001')].estadoSeriacion").value(org.hamcrest.Matchers.contains("BLOQUEADA")))
                .andExpect(jsonPath("$[?(@.clave=='3001')].prerrequisitos[0].nombre").value(org.hamcrest.Matchers.contains("Redes de Computadoras")))
                .andExpect(jsonPath("$[?(@.clave=='3001')].prerrequisitos[0].aprobado").value(org.hamcrest.Matchers.contains(false)))
                .andExpect(jsonPath("$[?(@.clave=='4001')].estadoSeriacion").value(org.hamcrest.Matchers.contains("SIN_PRERREQUISITOS")))
                .andExpect(jsonPath("$[?(@.clave=='4001')].prerrequisitos[0]", hasSize(0)));
    }

    @Test
    void inscribirSinPrerrequisitoAprobadoRetorna409ConNombreDelPrerrequisito() throws Exception {
        Materia poo = materiaRepository.save(new Materia(null, "Programación Orientada a Objetos", "INF-102", "POO", 8));
        Materia basesDatos = materiaRepository.save(new Materia(
                null, "Bases de Datos Avanzadas", "BDD-302", "BDD", 8,
                true, List.of(poo), List.of()
        ));

        Clase claseBloqueada = guardarClaseConHorario(
                "2001", "Grupo 01", basesDatos, periodoActivo, Dia.LUNES, 10, 0, 12, 0);

        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseBloqueada.getId() + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Programación Orientada a Objetos")))
                .andExpect(jsonPath("$.detalles[0]", containsString("Programación Orientada a Objetos")));

        assertEquals(0, inscripcionRepository.count());
    }

    @Test
    void inscribirGruposTraslapadosRetorna409YBloquesContiguosRetorna201() throws Exception {
        Materia arq = materiaRepository.save(new Materia(null, "Arquitectura de Software", "ARQ-401", "ARQ", 8));
        Materia redes = materiaRepository.save(new Materia(null, "Redes de Computadoras", "RED-601", "RED", 8));
        Materia calculo = materiaRepository.save(new Materia(null, "Cálculo Integral", "MAT-201", "CAL", 8));

        Clase claseArq = guardarClaseConHorario(
                "5502", "Grupo 01", arq, periodoActivo, Dia.LUNES, 10, 0, 12, 0);
        Clase claseRedesTraslapada = guardarClaseConHorario(
                "8841", "Grupo 02", redes, periodoActivo, Dia.LUNES, 11, 0, 13, 0);
        Clase claseCalculoContigua = guardarClaseConHorario(
                "9100", "Grupo 01", calculo, periodoActivo, Dia.LUNES, 12, 0, 14, 0);

        // Traslape dentro del mismo request -> 409 Conflict nombrando la clase en conflicto
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseArq.getId() + "," + claseRedesTraslapada.getId() + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Arquitectura de Software")));

        assertEquals(0, inscripcionRepository.count());

        // Bloques contiguos (10:00-12:00 y 12:00-14:00) -> 201 Created
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseArq.getId() + "," + claseCalculoContigua.getId() + "]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)));

        // Traslape contra inscripción ya activa -> 409 Conflict
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseRedesTraslapada.getId() + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Arquitectura de Software")));
    }

    @Test
    void inscripcionBajaNoCausaEmpalmeYReprobadaNoCumpleSeriacion() throws Exception {
        Materia poo = materiaRepository.save(new Materia(null, "Programación Orientada a Objetos", "INF-102", "POO", 8));
        Materia bd = materiaRepository.save(new Materia(
                null, "Bases de Datos", "BDD-201", "BD", 8,
                true, List.of(poo), List.of()
        ));
        Materia arq = materiaRepository.save(new Materia(null, "Arquitectura de Software", "ARQ-401", "ARQ", 8));

        Clase clasePooReprobada = guardarClaseConHorario(
                "1001", "Grupo 01", poo, periodoAnterior, Dia.LUNES, 8, 0, 10, 0);
        Inscripcion reprobada = new Inscripcion(
                null, LocalDateTime.now().minusMonths(4), 55.0f, EstadoInscripcion.REPROBADA, clasePooReprobada
        );
        reprobada.setAlumno(alumno);
        inscripcionRepository.save(reprobada);

        Clase claseDadaDeBaja = guardarClaseConHorario(
                "5502", "Grupo 01", arq, periodoActivo, Dia.MIERCOLES, 10, 0, 12, 0);
        Inscripcion baja = new Inscripcion(
                null, LocalDateTime.now().minusDays(1), 0.0f, EstadoInscripcion.BAJA, claseDadaDeBaja
        );
        baja.setAlumno(alumno);
        inscripcionRepository.save(baja);

        Clase claseBd = guardarClaseConHorario(
                "2001", "Grupo 01", bd, periodoActivo, Dia.MIERCOLES, 10, 0, 12, 0);
        Clase claseOtraEnMismoHorario = guardarClaseConHorario(
                "5503", "Grupo 02", arq, periodoActivo, Dia.MIERCOLES, 10, 0, 12, 0);

        // Prerrequisito en estado REPROBADA no habilita la materia siguiente
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseBd.getId() + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Programación Orientada a Objetos")));

        // Una inscripción dada de BAJA no debe bloquear un horario equivalente
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"claseIDs\":[" + claseOtraEnMismoHorario.getId() + "]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void dosInscripcionesSimultaneasAlUltimoCupoNoExcedenCapacidadMaxima() throws Exception {
        Alumno segundoAlumno = alumnoRepository.save(Alumno.builder()
                .nombre("Carlos")
                .apellidoPaterno("Ramírez")
                .apellidoMaterno("Test")
                .correo("carlos.test@potros.itson.edu.mx")
                .correoInstitucional("carlos.test@potros.itson.edu.mx")
                .contrasena("$2a$10$hashDePruebaNoUsadoEnJwt")
                .telefono("6441234568")
                .rol(Rol.ALUMNO)
                .matricula("0021000199")
                .build());

        Materia redes = materiaRepository.save(new Materia(null, "Redes de Computadoras", "RED-601", "RED", 8));
        Clase claseUltimoCupo = claseRepository.save(
                new Clase(null, "Grupo Único", "7701", 1, null, redes, periodoActivo, List.of())
        );

        CyclicBarrier barrera = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> resultado1 = executor.submit(
                    tareaInscripcionConcurrente(barrera, alumno.getId(), claseUltimoCupo.getId()));
            Future<Boolean> resultado2 = executor.submit(
                    tareaInscripcionConcurrente(barrera, segundoAlumno.getId(), claseUltimoCupo.getId()));

            boolean exito1 = resultado1.get(10, TimeUnit.SECONDS);
            boolean exito2 = resultado2.get(10, TimeUnit.SECONDS);

            int exitosas = (exito1 ? 1 : 0) + (exito2 ? 1 : 0);
            assertEquals(1, exitosas);
            long inscritosTotales = inscripcionRepository.findAll().stream()
                    .filter(i -> i.getClase() != null
                            && i.getClase().getId().equals(claseUltimoCupo.getId())
                            && i.getEstado() != EstadoInscripcion.BAJA)
                    .count();
            assertEquals(1L, inscritosTotales);
        } finally {
            executor.shutdownNow();
        }
    }

    private Callable<Boolean> tareaInscripcionConcurrente(CyclicBarrier barrera, Long alumnoId, Long claseId) {
        return () -> {
            barrera.await(5, TimeUnit.SECONDS);
            try {
                cargaAcademicaService.inscribirClases(alumnoId, List.of(claseId));
                return true;
            } catch (BusinessRuleException ex) {
                return false;
            }
        };
    }

    private Clase guardarClaseConHorario(String clave, String nombre, Materia materia, PeriodoEscolar periodo,
                                        Dia dia, int horaInicio, int minInicio, int horaFin, int minFin) {
        Clase clase = claseRepository.save(new Clase(null, nombre, clave, 30, null, materia, periodo, List.of()));
        horarioClaseRepository.save(new HorarioClase(
                null,
                LocalTime.of(horaInicio, minInicio),
                LocalTime.of(horaFin, minFin),
                dia,
                "Lab TIC-3",
                clase
        ));
        return clase;
    }
}
