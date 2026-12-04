package com.example.PanelAdministrativo.config;

import com.example.PanelAdministrativo.dto.ErrorDTO;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Manejador personalizado para errores de autorización o falta de permisos (HTTP 403 Forbidden) en la API REST.
 *
 * Garantiza que si un usuario ya autenticado (con token válido) intenta ejecutar una acción
 * para la cual no tiene privilegios, Spring Security responda con el mismo contrato JSON (ErrorDTO)
 * en lugar de devolver una página HTML por defecto o un cuerpo vacío.
 */
public class RestAccessDeniedHandler implements AccessDeniedHandler {
    /**
     * Se ejecuta automáticamente cuando un usuario autenticado intenta acceder a un recurso
     * restringido para su rol o nivel de permisos.
     *
     * @param request               La petición HTTP que intentó acceder al recurso protegido.
     * @param response              La respuesta HTTP donde escribiremos el código 403 y el JSON de error.
     * @param accessDeniedException La excepción que detalla el rechazo de permisos.
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException) throws IOException, ServletException {
        //HTTP 403 (Prohibido / Sin permisos suficientes)
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        ErrorDTO error = new ErrorDTO(
                "Acceso denegado",
                List.of("No tienes permisos para acceder a este recurso."),
                LocalDateTime.now()
        );
        // Serializa el ErrorDTO a texto JSON
        ObjectMapper mapper = new ObjectMapper();
        response.getWriter().write(mapper.writeValueAsString(error));
    }
}
