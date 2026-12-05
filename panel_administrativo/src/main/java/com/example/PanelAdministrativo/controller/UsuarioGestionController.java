package com.example.PanelAdministrativo.controller;

import com.example.PanelAdministrativo.config.AuthInterceptor;
import com.example.PanelAdministrativo.dto.UsuarioEdicionFormDTO;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import com.example.PanelAdministrativo.repository.CarreraRepository;
import com.example.PanelAdministrativo.service.GestionUsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Edición y eliminación de cuentas desde el panel administrativo.
 * El listado de cuentas vive en {@code /registro-usuarios}.
 */
@Controller
@RequestMapping("/admin/usuarios")
public class UsuarioGestionController {

    private static final String REGISTRO = "redirect:/registro-usuarios";

    private final GestionUsuarioService gestionUsuarioService;
    private final CarreraRepository carreraRepository;

    public UsuarioGestionController(GestionUsuarioService gestionUsuarioService,
                                    CarreraRepository carreraRepository) {
        this.gestionUsuarioService = gestionUsuarioService;
        this.carreraRepository = carreraRepository;
    }

    @GetMapping("/{id}/editar")
    public String mostrarEdicion(@PathVariable Long id, HttpServletRequest request, Model model,
                                 RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("cuenta", gestionUsuarioService.obtenerCuenta(id, sesionUsuarioId(request)));
            if (!model.containsAttribute("cuentaForm")) {
                model.addAttribute("cuentaForm", gestionUsuarioService.obtenerFormulario(id));
            }
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
            return REGISTRO;
        }
        model.addAttribute("carreras", carreraRepository.findAll());
        model.addAttribute("nombreUsuario", nombreSesion(request));
        return "editar-usuario";
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Long id,
                             @ModelAttribute("cuentaForm") UsuarioEdicionFormDTO form,
                             @RequestParam(value = "foto", required = false) MultipartFile foto,
                             RedirectAttributes redirectAttributes) {
        try {
            gestionUsuarioService.actualizar(id, form, foto);
            redirectAttributes.addFlashAttribute("mensajeExito", "Cuenta actualizada correctamente.");
            return REGISTRO;
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
            redirectAttributes.addFlashAttribute("cuentaForm", form);
            return "redirect:/admin/usuarios/" + id + "/editar";
        }
    }

    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, HttpServletRequest request,
                           RedirectAttributes redirectAttributes) {
        try {
            gestionUsuarioService.eliminar(id, sesionUsuarioId(request));
            redirectAttributes.addFlashAttribute("mensajeExito", "Cuenta eliminada correctamente.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("mensajeError", ex.getMessage());
        }
        return REGISTRO;
    }

    private Long sesionUsuarioId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object id = session == null ? null : session.getAttribute(AuthInterceptor.SESSION_USUARIO_ID);
        return id instanceof Long valor ? valor : null;
    }

    private Object nombreSesion(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object nombre = session == null ? null : session.getAttribute(AuthInterceptor.SESSION_USUARIO_NOMBRE);
        return nombre == null ? "Administrador" : nombre;
    }
}
