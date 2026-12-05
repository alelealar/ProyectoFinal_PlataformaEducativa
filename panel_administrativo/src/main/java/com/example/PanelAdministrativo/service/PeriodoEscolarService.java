package com.example.PanelAdministrativo.service;
import com.example.PanelAdministrativo.dto.ResumenPeriodoDTO;
import com.example.PanelAdministrativo.model.Clase;
import com.example.PanelAdministrativo.model.EstadoInscripcion;
import com.example.PanelAdministrativo.model.PeriodoEscolar;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.PeriodoEscolarRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class PeriodoEscolarService {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("d MMM", new Locale("es", "MX"));

    @Autowired
    private PeriodoEscolarRepository periodoEscolarRepository;

    @Autowired
    private ClaseRepository claseRepository;

    @Autowired
    private AlumnoService alumnoService;

    /**
     * Calcula los datos mostrados en la vista de periodos escolares para el periodo indicado.
     *
     * @param periodo periodo activo; si es nulo se regresan todos los valores en cero
     * @return resumen con matriculados, avance del ciclo, aforo, docentes y periodos archivados
     */
    @Transactional(readOnly = true)
    public ResumenPeriodoDTO construirResumen(PeriodoEscolar periodo) {
        ResumenPeriodoDTO resumen = new ResumenPeriodoDTO();
        if (periodo == null) {
            resumen.setEstadoPeriodo("Sin periodo activo");
            resumen.setEstadoInscripcion("SIN_PERIODO");
            resumen.setTextoEstadoInscripcion("• Sin periodo activo");
            return resumen;
        }

        List<Clase> clases = claseRepository.findByPeriodoEscolar_Id(periodo.getId());

        long capacidad = 0;
        long ocupados = 0;
        for (Clase clase : clases) {
            capacidad += clase.getCupoMaximo();
            if (clase.getInscripciones() != null) {
                ocupados += clase.getInscripciones().stream()
                        .filter(inscripcion -> inscripcion.getEstado() != EstadoInscripcion.BAJA)
                        .count();
            }
        }

        resumen.setMatriculados(alumnoService.contarMatriculadosActivos(periodo.getId()));
        resumen.setPorcentajeAforo(capacidad > 0 ? (int) Math.round(ocupados * 100.0 / capacidad) : 0);
        resumen.setDocentesAsignados(clases.stream()
                .map(Clase::getMaestro)
                .filter(Objects::nonNull)
                .map(maestro -> maestro.getId())
                .distinct()
                .count());

        if (periodo.getFechaInicio() != null && periodo.getFechaFin() != null) {
            long dias = ChronoUnit.DAYS.between(periodo.getFechaInicio(), periodo.getFechaFin());
            int totalSemanas = (int) Math.max(1, Math.ceil((dias + 1) / 7.0));
            LocalDate hoy = LocalDate.now();
            int semanaActual;
            if (hoy.isBefore(periodo.getFechaInicio())) {
                semanaActual = 0;
            } else {
                semanaActual = (int) Math.min(totalSemanas,
                        ChronoUnit.DAYS.between(periodo.getFechaInicio(), hoy) / 7 + 1);
            }
            resumen.setTotalSemanas(totalSemanas);
            resumen.setSemanaActual(semanaActual);
            resumen.setPorcentajeAvance((int) Math.round(semanaActual * 100.0 / totalSemanas));
        }

        resumen.setClasesActivas(clases.size());
        LocalDate ahora = LocalDate.now();
        resumen.setEstadoPeriodo(calcularEstadoPeriodo(periodo, ahora));
        calcularEstadoInscripcion(periodo, ahora, resumen);

        resumen.setPeriodosArchivados(periodoEscolarRepository.countByActivoFalse());

        return resumen;
    }

    private String calcularEstadoPeriodo(PeriodoEscolar periodo, LocalDate hoy) {
        if (periodo.getFechaInicio() == null || periodo.getFechaFin() == null) {
            return "Sin fechas definidas";
        }
        if (hoy.isBefore(periodo.getFechaInicio())) {
            return "Próximo";
        }
        if (hoy.isAfter(periodo.getFechaFin())) {
            return "Finalizado";
        }
        return "En Ejecución";
    }

    private void calcularEstadoInscripcion(PeriodoEscolar periodo, LocalDate hoy, ResumenPeriodoDTO resumen) {
        LocalDate inicio = periodo.getFechaInicioInscripcion();
        LocalDate fin = periodo.getFechaFinInscripcion();
        if (inicio == null || fin == null) {
            resumen.setEstadoInscripcion("SIN_DATOS");
            resumen.setTextoEstadoInscripcion("• Sin fechas de inscripción");
        } else if (hoy.isBefore(inicio)) {
            resumen.setEstadoInscripcion("PROXIMA");
            resumen.setTextoEstadoInscripcion("• Pendiente • Abre el " + inicio.format(FORMATO_FECHA));
        } else if (hoy.isAfter(fin)) {
            resumen.setEstadoInscripcion("CERRADA");
            resumen.setTextoEstadoInscripcion("• Cerrado • Cerró el " + fin.format(FORMATO_FECHA));
        } else {
            long dias = ChronoUnit.DAYS.between(hoy, fin);
            resumen.setEstadoInscripcion("ABIERTA");
            resumen.setTextoEstadoInscripcion("• Activo • Cierra en " + dias + (dias == 1 ? " día" : " días"));
        }
    }

}
