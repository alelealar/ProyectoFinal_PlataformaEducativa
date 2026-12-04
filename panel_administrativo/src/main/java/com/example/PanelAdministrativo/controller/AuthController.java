package com.example.PanelAdministrativo.controller;

import com.example.PanelAdministrativo.config.AuthInterceptor;
import com.example.PanelAdministrativo.model.Usuario;
import com.example.PanelAdministrativo.service.ClaseService;
import com.example.PanelAdministrativo.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

@Controller
public class AuthController {

    private final UsuarioService usuarioService;

    public AuthController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping("/")
    public String inicio() {
        return "redirect:/login";
    }

    @GetMapping("/login")
    public String mostrarLogin(HttpServletRequest request) {
        // Revisa si Spring Security ya tiene una sesión autenticada activa (reemplaza a AuthInterceptor)
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            return "redirect:/panel-administrador";
        }
        return "login";
    }

    @PostMapping("/login")
    public String procesarLogin(@RequestParam("correo") String email,
                                @RequestParam("password") String password,
                                HttpServletRequest request,
                                HttpServletResponse response,
                                Model model) {

        Usuario administrador = usuarioService.autenticarAdministrador(email, password);

        if (administrador == null) {
            model.addAttribute("error", "Credenciales inválidas. Inténtalo de nuevo.");
            model.addAttribute("email", email);
            return "login";
        }

        HttpSession sesionAnterior = request.getSession(false);
        if (sesionAnterior != null) {
            sesionAnterior.invalidate();
        }

        HttpSession session = request.getSession(true);
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_ID, administrador.getId());
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_ROL, UsuarioService.ROL_ADMIN);
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_NOMBRE, administrador.getNombre());

        // Crea la credencial oficial de Spring Security con el rol ROLE_ADMIN
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                administrador.getCorreo(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        // Crea una "caja" de seguridad nueva y vacía para esta petición
        SecurityContext context = SecurityContextHolder.createEmptyContext();

        // Mete la credencial del administrador (authToken) dentro de esa caja
        context.setAuthentication(authToken);

        // Le entrega esa caja a Spring Security para que sepa quién es el usuario ahorita mismo
        SecurityContextHolder.setContext(context);

        // Guarda esa caja dentro de la sesión HTTP (cookie JSESSIONID) para que no se borre al cambiar de pantalla
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);

        return "redirect:/panel-administrador";
    }
    // Se eliminó @GetMapping("/logout") porque ahora panelFilterChain en SecurityConfig maneja POST /logout automáticamente
}