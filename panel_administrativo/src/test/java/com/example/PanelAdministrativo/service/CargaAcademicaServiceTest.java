package com.example.PanelAdministrativo.service;

import com.example.PanelAdministrativo.dto.ClaseCatalogoDTO;
import com.example.PanelAdministrativo.dto.EstadoSeriacion;
import com.example.PanelAdministrativo.dto.InscripcionAlumnoDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.model.Clase;
import com.example.PanelAdministrativo.model.Dia;
import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.model.HorarioClase;
import com.example.PanelAdministrativo.model.Inscripcion;
import com.example.PanelAdministrativo.model.Materia;
import com.example.PanelAdministrativo.model.PeriodoEscolar;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.InscripcionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de {@link CargaAcademicaService} para seriación (1.8)
 * y validación de empalmes horarios (1.9).
 */
@ExtendWith(MockitoExtension.class)
class CargaAcademicaServiceTest {

    @Mock
    private ClaseRepository claseRepository;

    @Mock
    private InscripcionRepository inscripcionRepository;

    @Mock
    private MateriaService materiaService;

    @Mock
    private AlumnoRepository alumnoRepository;

    @InjectMocks
    private CargaAcademicaService cargaAcademicaService;

    private PeriodoEscolar periodoActivo;
    private Alumno alumno;
    private Materia poo;
    private Materia estructuras;
    private Materia basesDatosAvanzadas;

    @BeforeEach
    void setUp() {
        periodoActivo = new PeriodoEscolar(
                1L, "2026-1",
                LocalDate.of(2026, 1, 15), LocalDate.of(2026, 5, 30),
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 20),
                true
        );
        alumno = Alumno.builder()
                .id(10L)
                .matricula("0021000099")
                .nombre("Valeria")
                .apellidoPaterno("Méndez")
                .build();

        poo = new Materia(100L, "Programación Orientada a Objetos", "INF-102", "POO", 8);
        estructuras = new Materia(101L, "Estructuras de Datos", "INF-201", "ED", 8);
        basesDatosAvanzadas = new Materia(
                102L, "Bases de Datos Avanzadas", "BDD-302", "BDD", 8,
                true, List.of(poo, estructuras), List.of()
        );
    }

    @Test
    void catalogoExponePrerrequisitosYEstadoSeriacionParaAlumno() {
        Clase claseSinPrereq = crearClase(1L, "1001", "Grupo 01", poo,
                List.of(horario(Dia.LUNES, 8, 0, 10, 0)));
        Clase claseBloqueada = crearClase(2L, "2001", "Grupo 01", basesDatosAvanzadas,
                List.of(horario(Dia.MARTES, 10, 0, 12, 0)));

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(claseRepository.findByPeriodoEscolar_Id(1L)).thenReturn(List.of(claseSinPrereq, claseBloqueada));
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of(poo.getId()));

        List<ClaseCatalogoDTO> catalogo = cargaAcademicaService.obtenerCatalogoActivo(10L);

        assertEquals(2, catalogo.size());
        assertEquals(EstadoSeriacion.SIN_PRERREQUISITOS, catalogo.get(0).estadoSeriacion());
        assertTrue(catalogo.get(0).prerrequisitos().isEmpty());

        ClaseCatalogoDTO bddDto = catalogo.get(1);
        assertEquals(EstadoSeriacion.BLOQUEADA, bddDto.estadoSeriacion());
        assertEquals(2, bddDto.prerrequisitos().size());
        assertTrue(bddDto.prerrequisitos().get(0).aprobado());
        assertEquals("Programación Orientada a Objetos", bddDto.prerrequisitos().get(0).nombre());
        assertFalse(bddDto.prerrequisitos().get(1).aprobado());
        assertEquals("Estructuras de Datos", bddDto.prerrequisitos().get(1).nombre());
    }

    @Test
    void catalogoMarcaSeriacionCumplidaCuandoTodosPrerrequisitosEstanAprobados() {
        Clase claseCumplida = crearClase(2L, "2001", "Grupo 01", basesDatosAvanzadas, List.of());

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(claseRepository.findByPeriodoEscolar_Id(1L)).thenReturn(List.of(claseCumplida));
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of(poo.getId(), estructuras.getId()));

        List<ClaseCatalogoDTO> catalogo = cargaAcademicaService.obtenerCatalogoActivo(10L);

        assertEquals(1, catalogo.size());
        assertEquals(EstadoSeriacion.CUMPLIDA, catalogo.get(0).estadoSeriacion());
        assertTrue(catalogo.get(0).prerrequisitos().stream().allMatch(p -> p.aprobado()));
    }

    @Test
    void inscribirSinPrerrequisitoAprobadoDevuelve409ConNombreDePrerrequisito() {
        Clase claseBloqueada = crearClase(2L, "2001", "Grupo 01", basesDatosAvanzadas,
                List.of(horario(Dia.LUNES, 10, 0, 12, 0)));

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(alumnoRepository.findById(10L)).thenReturn(Optional.of(alumno));
        when(inscripcionRepository.findActivasDelPeriodo(10L, 1L, EstadoInscripcion.BAJA)).thenReturn(List.of());
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of(poo.getId()));
        when(claseRepository.findByIdWithLock(2L)).thenReturn(Optional.of(claseBloqueada));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> cargaAcademicaService.inscribirClases(10L, List.of(2L))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("Estructuras de Datos"));
        verify(inscripcionRepository, never()).save(any());
    }

    @Test
    void inscribirConEmpalmeContraInscripcionActivaDevuelve409ConNombreDeClase() {
        Materia arquitectura = new Materia(103L, "Arquitectura de Software", "ARQ-401", "ARQ", 8);
        Materia redes = new Materia(104L, "Redes de Computadoras", "RED-601", "RED", 8);

        Clase claseActiva = crearClase(1L, "5502", "Grupo 01", arquitectura,
                List.of(horario(Dia.MARTES, 14, 0, 16, 0)));
        Inscripcion inscripcionActiva = new Inscripcion(99L, null, EstadoInscripcion.INSCRITA, claseActiva);

        Clase claseNueva = crearClase(2L, "8841", "Grupo 02", redes,
                List.of(horario(Dia.MARTES, 15, 0, 17, 0)));

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(alumnoRepository.findById(10L)).thenReturn(Optional.of(alumno));
        when(inscripcionRepository.findActivasDelPeriodo(10L, 1L, EstadoInscripcion.BAJA))
                .thenReturn(List.of(inscripcionActiva));
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of());
        when(claseRepository.findByIdWithLock(2L)).thenReturn(Optional.of(claseNueva));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> cargaAcademicaService.inscribirClases(10L, List.of(2L))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("Arquitectura de Software"));
        verify(inscripcionRepository, never()).save(any());
    }

    @Test
    void inscribirDosClasesDelMismoRequestQueSeTraslapanDevuelve409SinGuardarNinguna() {
        Materia arquitectura = new Materia(103L, "Arquitectura de Software", "ARQ-401", "ARQ", 8);
        Materia redes = new Materia(104L, "Redes de Computadoras", "RED-601", "RED", 8);

        Clase clase1 = crearClase(1L, "5502", "Grupo 01", arquitectura,
                List.of(horario(Dia.JUEVES, 10, 0, 12, 0)));
        Clase clase2 = crearClase(2L, "8841", "Grupo 02", redes,
                List.of(horario(Dia.JUEVES, 11, 30, 13, 30)));

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(alumnoRepository.findById(10L)).thenReturn(Optional.of(alumno));
        when(inscripcionRepository.findActivasDelPeriodo(10L, 1L, EstadoInscripcion.BAJA))
                .thenReturn(List.of());
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of());
        when(claseRepository.findByIdWithLock(1L)).thenReturn(Optional.of(clase1));
        when(claseRepository.findByIdWithLock(2L)).thenReturn(Optional.of(clase2));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> cargaAcademicaService.inscribirClases(10L, List.of(1L, 2L))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("Arquitectura de Software"));
        verify(inscripcionRepository, never()).save(any());
    }

    @Test
    void inscribirBloquesContiguosYConPrerrequisitoAprobadoSiSePermite() {
        Materia redes = new Materia(104L, "Redes de Computadoras", "RED-601", "RED", 8);
        Clase clasePrerreqCumplido = crearClase(1L, "2001", "Grupo 01", basesDatosAvanzadas,
                List.of(horario(Dia.LUNES, 10, 0, 12, 0)));
        Clase claseContigua = crearClase(2L, "8841", "Grupo 02", redes,
                List.of(horario(Dia.LUNES, 12, 0, 14, 0)));

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(alumnoRepository.findById(10L)).thenReturn(Optional.of(alumno));
        when(inscripcionRepository.findActivasDelPeriodo(10L, 1L, EstadoInscripcion.BAJA))
                .thenReturn(List.of())
                .thenReturn(List.of(
                        new Inscripcion(1L, null, EstadoInscripcion.INSCRITA, clasePrerreqCumplido),
                        new Inscripcion(2L, null, EstadoInscripcion.INSCRITA, claseContigua)
                ));
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of(poo.getId(), estructuras.getId()));
        when(claseRepository.findByIdWithLock(1L)).thenReturn(Optional.of(clasePrerreqCumplido));
        when(claseRepository.findByIdWithLock(2L)).thenReturn(Optional.of(claseContigua));

        List<InscripcionAlumnoDTO> resultado = cargaAcademicaService.inscribirClases(10L, List.of(1L, 2L));

        assertEquals(2, resultado.size());
        verify(inscripcionRepository, times(2)).save(any(Inscripcion.class));
    }

    @Test
    void inscribirRechazaCuandoCupoConfirmadoBajoBloqueoYaAlcanzoCapacidad() {
        Clase claseUltimoCupo = new Clase(5L, "Grupo Único", "5001", 1, null, poo, periodoActivo, List.of());
        Inscripcion inscripcionOtroAlumno = new Inscripcion(88L, null, EstadoInscripcion.INSCRITA, claseUltimoCupo);

        when(materiaService.obtenerPeriodoActivo()).thenReturn(Optional.of(periodoActivo));
        when(alumnoRepository.findById(10L)).thenReturn(Optional.of(alumno));
        when(inscripcionRepository.findActivasDelPeriodo(10L, 1L, EstadoInscripcion.BAJA))
                .thenReturn(List.of());
        when(inscripcionRepository.findMateriaIdsAprobadas(10L, EstadoInscripcion.APROBADA))
                .thenReturn(List.of());
        when(claseRepository.findByIdWithLock(5L)).thenReturn(Optional.of(claseUltimoCupo));
        when(inscripcionRepository.findActivasPorClaseWithLock(5L, EstadoInscripcion.BAJA))
                .thenReturn(List.of(inscripcionOtroAlumno));

        BusinessRuleException ex = assertThrows(
                BusinessRuleException.class,
                () -> cargaAcademicaService.inscribirClases(10L, List.of(5L))
        );

        assertTrue(ex.getMessage().contains("cupo disponible"));
        verify(inscripcionRepository, never()).save(any());
    }

    private Clase crearClase(Long id, String clave, String nombre, Materia materia, List<HorarioClase> horarios) {
        Clase clase = new Clase(id, nombre, clave, 30, null, materia, periodoActivo, horarios);
        for (HorarioClase h : horarios) {
            h.setClase(clase);
        }
        return clase;
    }

    private HorarioClase horario(Dia dia, int horaInicio, int minInicio, int horaFin, int minFin) {
        return new HorarioClase(
                null,
                LocalTime.of(horaInicio, minInicio),
                LocalTime.of(horaFin, minFin),
                dia,
                "Aula 101",
                null
        );
    }
}
