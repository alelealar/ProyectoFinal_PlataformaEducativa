package com.example.PanelAdministrativo.controller;

import com.example.PanelAdministrativo.config.AuthInterceptor;
import com.example.PanelAdministrativo.dto.PeriodoFormDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.service.PeriodoGestionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Gestión de periodos escolares. La seguridad de {@code /admin/**} la aplica {@code panelFilterChain}
 * (solo ROLE_ADMIN).
 */
@Controller
@RequestMapping("/admin/periodos")
public class PeriodoGestionController {

    private static final String PAGINA = "gestion-periodos";
    private static final String LISTADO = "redirect:/admin/periodos";

    private final PeriodoGestionService periodoGestionService;

    public PeriodoGestionController(PeriodoGestionService periodoGestionService) {
        this.periodoGestionService = periodoGestionService;
    }

    @GetMapping
    public String listar(HttpServletRequest request, Model model) {
        if (!model.containsAttribute("periodoForm")) {
            model.addAttribute("periodoForm", new PeriodoFormDTO());
        }
        model.addAttribute("periodos", periodoGestionService.listar());
        model.addAttribute("nombreUsuario", nombreSesion(request));
        return PAGINA;
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable Long id, HttpServletRequest request, Model model,
                         RedirectAttributes redirectAttributes) {
        try {
            if (!model.containsAttribute("periodoForm")) {
                model.addAttribute("periodoForm", periodoGestionService.obtenerFormulario(id));
            }
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
            return LISTADO;
        }
        model.addAttribute("periodoId", id);
        model.addAttribute("periodos", periodoGestionService.listar());
        model.addAttribute("nombreUsuario", nombreSesion(request));
        return PAGINA;
    }

    @PostMapping
    public String crear(@ModelAttribute("periodoForm") PeriodoFormDTO form, RedirectAttributes redirectAttributes) {
        try {
            periodoGestionService.crear(form);
            redirectAttributes.addFlashAttribute("mensajeExito", "Periodo creado correctamente.");
            return LISTADO;
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
            redirectAttributes.addFlashAttribute("periodoForm", form);
            return LISTADO;
        }
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Long id, @ModelAttribute("periodoForm") PeriodoFormDTO form,
                             RedirectAttributes redirectAttributes) {
        try {
            periodoGestionService.actualizar(id, form);
            redirectAttributes.addFlashAttribute("mensajeExito", "Periodo actualizado correctamente.");
            return LISTADO;
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
            redirectAttributes.addFlashAttribute("periodoForm", form);
            return "redirect:/admin/periodos/" + id + "/editar";
        }
    }

    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            periodoGestionService.eliminar(id);
            redirectAttributes.addFlashAttribute("mensajeExito", "Periodo eliminado correctamente.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
        }
        return LISTADO;
    }

    private Object nombreSesion(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object nombre = session == null ? null : session.getAttribute(AuthInterceptor.SESSION_USUARIO_NOMBRE);
        return nombre == null ? "Administrador" : nombre;
    }
}
