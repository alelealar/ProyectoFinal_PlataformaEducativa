package com.example.PanelAdministrativo.exception;

import com.example.PanelAdministrativo.dto.ErrorDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Manejador global de excepciones para los controladores de la API REST ({@link RestController}).
 *
 * Centraliza la captura de errores producidos durante el procesamiento de solicitudes HTTP
 * para devolver siempre una respuesta JSON estructurada mediante {@link ErrorDTO} con el código
 * de estado HTTP correspondiente (400, 401, 404, 422 o 500), evitando exponer detalles internos
 * del servidor al cliente y sin interferir con las vistas HTML del panel administrativo.
 */
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Captura errores de validación de campos anotados con {@code @Valid} en los DTOs de entrada.
     *
     * @param ex Excepción con el detalle de los campos inválidos.
     * @return Respuesta HTTP 400 (Bad Request) con la lista de errores por campo.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorDTO> manejarValidaciones(MethodArgumentNotValidException ex) {
        List<String> detalles = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            detalles.add(error.getField() + ": " + error.getDefaultMessage());
        }

        ErrorDTO errorDTO = new ErrorDTO(
                "Error en la validacion de datos de entrada",
                detalles,
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.BAD_REQUEST);
    }

    /**
     * Captura solicitudes con JSON mal formado, tipos de datos incompatibles o parámetros faltantes.
     *
     * @param ex Excepción originada por el formato o los argumentos de la petición.
     * @return Respuesta HTTP 400 (Bad Request) indicando que los datos enviados son inválidos.
     */
    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<ErrorDTO> manejarPeticionInvalida(Exception ex) {
        ErrorDTO errorDTO = new ErrorDTO(
                "Solicitud mal formada o parametros invalidos",
                List.of("Verifica el formato del JSON y los tipos de datos enviados."),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.BAD_REQUEST);
    }

    /**
     * Captura excepciones con estado HTTP explícito lanzadas desde la capa de servicio o controladores REST
     * (como 401 Unauthorized, 404 Not Found o 409 Conflict por seriación/empalme),
     * preservando su código de estado original en {@link ErrorDTO}.
     *
     * @param ex Excepción que contiene el código de estado HTTP y el motivo del error.
     * @return Respuesta HTTP con el código de estado correspondiente y el detalle en {@link ErrorDTO}.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorDTO> manejarResponseStatus(ResponseStatusException ex) {
        String detalle = (ex.getReason() != null && !ex.getReason().isBlank())
                ? ex.getReason()
                : ex.getMessage();
        ErrorDTO errorDTO = new ErrorDTO(
                detalle,
                List.of(detalle),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, ex.getStatusCode());
    }

    /**
     * Captura fallos de autenticación por credenciales incorrectas durante el inicio de sesión en la API.
     *
     * @param ex Excepción de credenciales inválidas.
     * @return Respuesta HTTP 401 (Unauthorized) con el detalle del error de autenticación.
     */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorDTO> manejarCredencialesInvalidas(BadCredentialsException ex) {
        ErrorDTO errorDTO = new ErrorDTO(
                "Credenciales invalidas",
                List.of(ex.getMessage() != null ? ex.getMessage() : "Usuario o contraseña incorrectos."),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.UNAUTHORIZED);
    }

    /**
     * Captura intentos de consulta o modificación sobre entidades inexistentes.
     *
     * @param ex Excepción que indica qué recurso no fue localizado.
     * @return Respuesta HTTP 404 (Not Found) con el mensaje descriptivo del recurso faltante.
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorDTO> manejarRecursoNoEncontrado(ResourceNotFoundException ex) {
        ErrorDTO errorDTO = new ErrorDTO(
                "El recurso solicitado no fue encontrado",
                List.of(ex.getMessage()),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.NOT_FOUND);
    }

    /**
     * Captura violaciones a reglas de negocio o restricciones de integridad en la base de datos.
     *
     * @param ex Excepción de regla de negocio o conflicto de integridad.
     * @return Respuesta HTTP 422 (Unprocessable Entity) explicando el conflicto funcional.
     */
    @ExceptionHandler({BusinessRuleException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ErrorDTO> manejarReglaNegocio(Exception ex) {
        String detalle;
        if (ex instanceof BusinessRuleException) {
            detalle = ex.getMessage();
        } else {
            detalle = "La operacion entra en conflicto con el estado actual de los datos.";
        }

        ErrorDTO errorDTO = new ErrorDTO(
                "Violacion en la regla de negocio",
                List.of(detalle),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * Manejador de respaldo para cualquier excepción no controlada en la API.
     * Registra la traza completa en el log del servidor sin exponer detalles técnicos al cliente.
     *
     * @param ex Excepción inesperada ocurrida en el servidor.
     * @return Respuesta HTTP 500 (Internal Server Error) con un mensaje genérico seguro.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorDTO> manejarExcepcion(Exception ex) {
        log.error("Error interno no controlado en la API", ex);

        ErrorDTO errorDTO = new ErrorDTO(
                "Ocurrio un error interno en el servidor",
                List.of("No fue posible procesar la solicitud. Intenta mas tarde."),
                LocalDateTime.now()
        );
        return new ResponseEntity<>(errorDTO, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}