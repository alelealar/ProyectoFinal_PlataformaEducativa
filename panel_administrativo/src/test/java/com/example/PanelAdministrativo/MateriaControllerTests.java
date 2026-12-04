package com.example.PanelAdministrativo;

import com.example.PanelAdministrativo.config.AuthInterceptor;
import com.example.PanelAdministrativo.service.UsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MateriaControllerTests {

    @Autowired
    private MockMvc mockMvc;

    private MockHttpSession crearSesionAdmin() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_ID, 1L);
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_ROL, UsuarioService.ROL_ADMIN);
        session.setAttribute(AuthInterceptor.SESSION_USUARIO_NOMBRE, "Administrador");
        return session;
    }

    @Test
    void redirigeALoginCuandoNoHaySesionDeAdministrador() throws Exception {
        mockMvc.perform(get("/gestion-materias"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(username = "admin@nexus.edu", roles = {"ADMIN"})
    void renderizaGestionDeMateriasParaAdministrador() throws Exception {
        mockMvc.perform(get("/gestion-materias").session(crearSesionAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("gestion-materias"))
                .andExpect(content().string(containsString("Gestión de materias y cupos")));
    }

    @Test
    @WithMockUser(username = "admin@nexus.edu", roles = {"ADMIN"})
    void rechazaPostSinTokenCsrfCon403() throws Exception {
        mockMvc.perform(post("/logout").session(crearSesionAdmin()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@nexus.edu", roles = {"ADMIN"})
    void permiteLogoutConTokenCsrf() throws Exception {
        mockMvc.perform(post("/logout")
                        .with(csrf())
                        .session(crearSesionAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}