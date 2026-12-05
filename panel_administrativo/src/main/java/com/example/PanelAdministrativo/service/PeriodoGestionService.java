package com.example.PanelAdministrativo.service;

import com.example.PanelAdministrativo.dto.PeriodoFilaDTO;
import com.example.PanelAdministrativo.dto.PeriodoFormDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.model.PeriodoEscolar;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.repository.PagoRepository;
import com.example.PanelAdministrativo.repository.PeriodoEscolarRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Alta, edición, activación y eliminación de periodos escolares.
 * Regla: como máximo un periodo activo a la vez.
 */
@Service
public class PeriodoGestionService {

    private final PeriodoEscolarRepository periodoRepository;
    private final ClaseRepository claseRepository;
    private final PagoRepository pagoRepository;

    public PeriodoGestionService(PeriodoEscolarRepository periodoRepository, ClaseRepository claseRepository,
                                 PagoRepository pagoRepository) {
        this.periodoRepository = periodoRepository;
        this.claseRepository = claseRepository;
        this.pagoRepository = pagoRepository;
    }

    @Transactional(readOnly = true)
    public List<PeriodoFilaDTO> listar() {
        return periodoRepository.findAll(Sort.by(Sort.Direction.DESC, "fechaInicio")).stream()
                .map(periodo -> new PeriodoFilaDTO(
                        periodo.getId(),
                        periodo.getNombrePeriodo(),
                        periodo.getFechaInicio(),
                        periodo.getFechaFin(),
                        periodo.isActivo(),
                        motivoBloqueo(periodo.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PeriodoFormDTO obtenerFormulario(Long id) {
        PeriodoEscolar periodo = buscar(id);
        PeriodoFormDTO form = new PeriodoFormDTO();
        form.setNombrePeriodo(periodo.getNombrePeriodo());
        form.setFechaInicio(periodo.getFechaInicio());
        form.setFechaFin(periodo.getFechaFin());
        form.setFechaInicioInscripcion(periodo.getFechaInicioInscripcion());
        form.setFechaFinInscripcion(periodo.getFechaFinInscripcion());
        form.setActivo(periodo.isActivo());
        return form;
    }

    @Transactional
    public void crear(PeriodoFormDTO form) {
        validar(form, null);
        if (form.isActivo()) {
            desactivarOtros(null);
        }
        PeriodoEscolar periodo = new PeriodoEscolar();
        aplicar(periodo, form);
        periodoRepository.save(periodo);
    }

    @Transactional
    public void actualizar(Long id, PeriodoFormDTO form) {
        PeriodoEscolar periodo = buscar(id);
        validar(form, id);
        if (form.isActivo()) {
            desactivarOtros(id);
        }
        aplicar(periodo, form);
        periodoRepository.save(periodo);
    }

    /**
     * Elimina el periodo si no tiene grupos abiertos ni pagos asociados.
     *
     * @throws BusinessRuleException con el motivo cuando la eliminación está bloqueada
     */
    @Transactional
    public void eliminar(Long id) {
        PeriodoEscolar periodo = buscar(id);
        String motivo = motivoBloqueo(id);
        if (motivo != null) {
            throw new BusinessRuleException(motivo);
        }
        periodoRepository.delete(periodo);
    }

    private String motivoBloqueo(Long periodoId) {
        long clases = claseRepository.countByPeriodoEscolar_Id(periodoId);
        if (clases > 0) {
            return "El periodo tiene " + clases + " grupo(s) abierto(s).";
        }
        long pagos = pagoRepository.countByPeriodoEscolar_Id(periodoId);
        if (pagos > 0) {
            return "El periodo tiene " + pagos + " pago(s) registrado(s).";
        }
        return null;
    }

    private void validar(PeriodoFormDTO form, Long idExcluido) {
        String nombre = form.getNombrePeriodo() == null ? "" : form.getNombrePeriodo().trim();
        if (nombre.isEmpty()) {
            throw new BusinessRuleException("El nombre del periodo es obligatorio.");
        }
        boolean repetido = idExcluido == null
                ? periodoRepository.existsByNombrePeriodoIgnoreCase(nombre)
                : periodoRepository.existsByNombrePeriodoIgnoreCaseAndIdNot(nombre, idExcluido);
        if (repetido) {
            throw new BusinessRuleException("Ya existe un periodo con el nombre \"" + nombre + "\".");
        }

        LocalDate inicio = form.getFechaInicio();
        LocalDate fin = form.getFechaFin();
        if (inicio == null || fin == null) {
            throw new BusinessRuleException("Las fechas de inicio y fin del periodo son obligatorias.");
        }
        if (fin.isBefore(inicio)) {
            throw new BusinessRuleException("La fecha de fin del periodo no puede ser anterior a la de inicio.");
        }

        LocalDate inicioInscripcion = form.getFechaInicioInscripcion();
        LocalDate finInscripcion = form.getFechaFinInscripcion();
        if (inicioInscripcion == null || finInscripcion == null) {
            throw new BusinessRuleException("Las fechas de inicio y cierre de inscripciones son obligatorias.");
        }
        if (finInscripcion.isBefore(inicioInscripcion)) {
            throw new BusinessRuleException("El cierre de inscripciones no puede ser anterior a su inicio.");
        }
    }

    /** Desactiva todos los periodos activos, excepto el indicado. */
    private void desactivarOtros(Long idExcluido) {
        for (PeriodoEscolar otro : periodoRepository.findAll()) {
            if (otro.isActivo() && !Objects.equals(otro.getId(), idExcluido)) {
                otro.setActivo(false);
                periodoRepository.save(otro);
            }
        }
    }

    private void aplicar(PeriodoEscolar periodo, PeriodoFormDTO form) {
        periodo.setNombrePeriodo(form.getNombrePeriodo().trim().replaceAll("\\s+", " "));
        periodo.setFechaInicio(form.getFechaInicio());
        periodo.setFechaFin(form.getFechaFin());
        periodo.setFechaInicioInscripcion(form.getFechaInicioInscripcion());
        periodo.setFechaFinInscripcion(form.getFechaFinInscripcion());
        periodo.setActivo(form.isActivo());
    }

    private PeriodoEscolar buscar(Long id) {
        return periodoRepository.findById(id)
                .orElseThrow(() -> new BusinessRuleException("El periodo solicitado no existe."));
    }
}
