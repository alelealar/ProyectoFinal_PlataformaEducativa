package com.example.PanelAdministrativo;

import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.model.Clase;
import com.example.PanelAdministrativo.repository.AlumnoRepository;
import com.example.PanelAdministrativo.repository.ClaseRepository;
import com.example.PanelAdministrativo.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiRestControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AlumnoRepository alumnoRepository;

    @Autowired
    private ClaseRepository claseRepository;

    @Autowired
    private JwtService jwtService;

    private String tokenValeria;

    @BeforeEach
    void prepararTokens() {
        Alumno valeria = alumnoRepository.findByMatricula("0021000099")
                .orElseThrow(() -> new IllegalStateException("Debe existir el alumno 0021000099 sembrado por DataInitializer"));
        tokenValeria = jwtService.generarTokenAlumno(valeria);
    }

    @Test
    void loginAlumnoExitosoDevuelve200YToken() throws Exception {
        String body = """
                {
                  "matricula": "0021000099",
                  "contrasena": "123456"
                }
                """;

        mockMvc.perform(post("/api/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.nombre").value("Valeria"));
    }

    @Test
    void loginAlumnoConCredencialesInvalidasDevuelve401() throws Exception {
        String body = """
                {
                  "matricula": "0021000099",
                  "contrasena": "clave_incorrecta"
                }
                """;

        mockMvc.perform(post("/api/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void peticionSinTokenJwtEnRutaProtegidaDevuelve401() throws Exception {
        mockMvc.perform(get("/api/clases"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void inscripcionConJsonMalFormadoOVacioDevuelve400() throws Exception {
        String bodyInvalido = """
                {
                  "claseIDs": []
                }
                """;

        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header("Authorization", "Bearer " + tokenValeria)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyInvalido))
                .andExpect(status().isBadRequest());
    }

    @Test
    void darDeBajaInscripcionInexistenteDevuelve404() throws Exception {
        mockMvc.perform(delete("/api/alumnos/me/inscripciones/999999")
                        .header("Authorization", "Bearer " + tokenValeria))
                .andExpect(status().isNotFound());
    }

    @Test
    void inscripcionConEmpalmeDeHorarioDevuelveConflictoDeNegocio422() throws Exception {
        List<Clase> clasesActivas = claseRepository.findAll().stream()
                .filter(c -> c.getPeriodoEscolar() != null && c.getPeriodoEscolar().isActivo())
                .toList();

        Long idClaseWeb = clasesActivas.stream()
                .filter(c -> "ISW301-A".equals(c.getClave()))
                .findFirst()
                .orElseThrow()
                .getId();

        Long idClaseArqEmpalmada = clasesActivas.stream()
                .filter(c -> "ISW302-A".equals(c.getClave()))
                .findFirst()
                .orElseThrow()
                .getId();

        String bodyEmpalme = "{\"claseIDs\": [" + idClaseWeb + ", " + idClaseArqEmpalmada + "]}";
        mockMvc.perform(post("/api/alumnos/me/inscripciones")
                        .header("Authorization", "Bearer " + tokenValeria)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyEmpalme))
                .andExpect(status().isUnprocessableEntity());
    }
}