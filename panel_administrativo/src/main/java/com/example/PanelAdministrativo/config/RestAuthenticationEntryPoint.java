package com.example.PanelAdministrativo.config;

import com.example.PanelAdministrativo.dto.ErrorDTO;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

/**
   Manejador personalizado para errores de autenticación (HTTP 401 Unauthorized) en la API REST.
   SE creó para reemplazar el comportamiento por defecto de HttpStatusEntryPoint (que devolvía
   un código 401 con el cuerpo vacío) y garantizar que toda la API responda con el contrato JSON
   estándar (ErrorDTO), incluso cuando Spring Security rechaza la petición en la capa de filtros
   antes de llegar a los controladores.

   Funcionalidad: Intercepta las peticiones sin token JWT válido o expirado hacia /api/** y
   escribe directamente en la respuesta HTTP un ErrorDTO serializado en formato JSON.
 */
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {
    /**
     * Se ejecuta automáticamente cuando un usuario anónimo o con token JWT inválido/expirado
     * intenta acceder a un endpoint protegido de /api/**.
     *
     * @param request       La petición HTTP entrante que fue rechazada.
     * @param response      La respuesta HTTP donde escribiremos el código 401 y el JSON de error.
     * @param authException La excepción de seguridad que indica por qué falló la autenticación.
     */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) throws IOException, ServletException {
        //HTTP 401 (No autorizado / No autenticado)
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        // Indica al cliente (Storefront / Postman) que el cuerpo de la respuesta viene en formato JSON UTF-8
        response.setContentType("application/json;charset=UTF-8");
        ErrorDTO error = new ErrorDTO(
                "No autenticado",
                List.of("Debes iniciar sesión o proporcionar un token válido."),
                LocalDateTime.now()
        );

        // Serializa el ErrorDTO a texto JSON
        ObjectMapper mapper = new ObjectMapper();
        response.getWriter().write(mapper.writeValueAsString(error));
    }
}
