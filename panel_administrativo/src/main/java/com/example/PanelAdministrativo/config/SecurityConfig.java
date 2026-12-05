package com.example.PanelAdministrativo.config;

import com.example.PanelAdministrativo.service.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5500,http://127.0.0.1:5500}")
    private String allowedOrigins;

    //TODA SEGURIDAD DE API REST
    @Bean
    @Order(1) //order es para ver cual filtro de seguridad de evalua primero
    public SecurityFilterChain apifilterChain(HttpSecurity http, JwtService jwtService) throws Exception {
        http
                // Solo aplica a peticiones que empiezan con /api
                .securityMatcher("/api/**")

                /*
                 * CORS (Cross-Origin Resource Sharing):
                 * Permite que el Storefront (que corre en otro puerto, ej. Live/Five Server en http://localhost:5500)
                 * pueda hacer peticiones fetch a esta API (http://localhost:8080/api/**).
                 * Solo se activa en esta cadena (/api/**) para no exponer el panel administrativo web.
                 */
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                /*
                    Como la API usa tokens JWT en el header de "Authorizarion" (lo del postman) y no cookies de sesion,
                    aqui si lleva CSRF para proteger porque aquí el permiso sí vive en una cookie de sesión (JSESSIONID)
                    que el navegador manda solo a cualquier lado. Para evitar que una página falsa envíe formularios a
                    escondidas usando tu sesión abierta, Spring exige un código secreto (_csrf) en cada formulario HTML.
                */
                .csrf(csrf -> csrf.disable())

                // Le dice a Spring que NO cree sesiones HTTP ni mande cookies JSESSIONID
                //sin esto, basicamente el sistema hace trabajo de mas y llena la memoria RAM
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Define qué rutas son públicas y cuáles requieren haber iniciado sesión
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll() // Permite peticiones preflight CORS sin token
                        .requestMatchers("/api/sesiones").permitAll() // El login del alumno debe ser público para poder pedir su token
                        .anyRequest().authenticated()
                )

                // Configura qué hacer cuando Spring Security bloquea una petición a /api/** antes de llegar a los controladores
                .exceptionHandling(ex -> ex
                        // Se dispara cuando el cliente NO envía token JWT, el token está mal formado o ya expiró (Error 401)
                        .authenticationEntryPoint(new RestAuthenticationEntryPoint())
                        // Se dispara cuando el cliente SÍ envió un token válido, pero su rol no tiene permiso para esa ruta (Error 403)
                        .accessDeniedHandler(new RestAccessDeniedHandler())
                )

                // Coloca nuestro filtro que lee el header "Authorization: Bearer <token>" ANTES del filtro estándar de Spring
                .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Define las reglas de origen cruzado (CORS) exclusivamente para /api/**:
     * - Orígenes: se leen desde application.properties (app.cors.allowed-origins) para no dejar URLs fijas en código.
     * - Métodos: los verbos REST permitidos más OPTIONS para las consultas preflight del navegador.
     * - Headers: Authorization (para el token JWT), Content-Type (JSON) y Accept.
     * - allowCredentials(false): porque usamos JWT en el header Authorization, no cookies de sesión.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origenes = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        configuration.setAllowedOrigins(origenes);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setExposedHeaders(List.of("Authorization"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    //PARA tod lo que NO empiece con /api/**
    @Bean
    @Order(2)
    public SecurityFilterChain panelFilterChain(HttpSecurity http) throws Exception {
        http
                /*
                Aqui no tenemos lo de CSRF porque aquí el permiso viaja en el token JWT (que tú mandas a mano en
                el header Authorization), no en una cookie automática del navegador. Como el navegador no manda el
                token solo, nadie puede falsificar una petición; por eso CSRF no hace falta y se apaga.
                 */
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/styles/**", "/js/**", "/images/**", "/error").permitAll()
                        .anyRequest().hasRole("ADMIN") // Cualquier otra pantalla exige que el usuario tenga el rol ROLE_ADMIN en sesión
                )

                // Qué hacer si alguien sin sesión o sin rol ADMIN intenta abrir una página protegida
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")) // Si no ha iniciado sesión, redirige al login
                        .accessDeniedPage("/login") // Si no tiene el rol adecuado, también lo manda a /login
                )

                // Configura el cierre de sesión automático de Spring Security (responde a POST /logout)
                .logout(logout -> logout
                        .logoutUrl("/logout") // dispara el cierre de sesion
                        .logoutSuccessUrl("/login") // redirige a la pagina del login ya que no se aceptaron las credenciales
                        .invalidateHttpSession(true) //borra la sesion
                );

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}