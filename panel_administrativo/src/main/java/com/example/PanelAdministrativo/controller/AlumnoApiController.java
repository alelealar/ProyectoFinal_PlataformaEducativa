package com.example.PanelAdministrativo.controller;
import com.example.PanelAdministrativo.service.FotoService;
import com.example.PanelAdministrativo.service.PagoService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Map;
import com.example.PanelAdministrativo.dto.AlumnoPerfilDTO;
import com.example.PanelAdministrativo.dto.CambiarContrasenaDTO;
import com.example.PanelAdministrativo.exception.WrongPasswordException;
import com.example.PanelAdministrativo.model.Alumno;
import com.example.PanelAdministrativo.service.AlumnoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/alumnos/me")
public class AlumnoApiController {

    private final AlumnoService alumnoService;
    private final PagoService pagoService;
    private final FotoService fotoService;

    public AlumnoApiController(AlumnoService alumnoService, PagoService pagoService, FotoService fotoService) {
        this.alumnoService = alumnoService;
        this.pagoService = pagoService;
        this.fotoService = fotoService;
    }


    @GetMapping
    public AlumnoPerfilDTO perfil(@AuthenticationPrincipal Long alumnoId) {
        Alumno alumno = alumnoService.buscarAlumnoPorId(alumnoId);
        if (alumno == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró al alumno.");
        }
        return new AlumnoPerfilDTO(
                alumno.getId(),
                alumno.getMatricula(),
                alumno.getNombre(),
                alumno.getApellidoPaterno(),
                alumno.getApellidoMaterno(),
                alumno.getCorreo(),
                alumno.getCorreoInstitucional(),
                alumno.getTelefono(),
                alumno.getCarrera() == null ? null : alumno.getCarrera().getNombre());
    }

    @PutMapping("/contrasena")
    public ResponseEntity<Void> cambiarContrasena(@AuthenticationPrincipal Long alumnoId,
                                                  @Valid @RequestBody CambiarContrasenaDTO solicitud) {
        try {
            alumnoService.cambiarContrasena(alumnoId,
                    solicitud.contrasenaActual(), solicitud.contrasenaNueva());
        } catch (WrongPasswordException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        return ResponseEntity.noContent().build();
    }
    // Sube la foto de perfil del alumno autenticado a Cloudinary y guarda su URL
    @PostMapping(value = "/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> actualizarFoto(@AuthenticationPrincipal Long alumnoId,
                                              @RequestParam("foto") MultipartFile foto) {
        String fotoUrl = fotoService.subirFoto(foto);
        alumnoService.actualizarFoto(alumnoId, fotoUrl);
        return Map.of("fotoUrl", fotoUrl);
    }

    // Consultar pagos del alumno autenticado
    @GetMapping("/pagos")
    public List<Map<String, Object>> consultarPagos(@AuthenticationPrincipal Long alumnoId) {
        return pagoService.obtenerPagosPorAlumno(alumnoId)
                .stream()
                .map(pago -> {
                    Map<String, Object> datos = new java.util.HashMap<>();
                    datos.put("id", pago.getId());
                    datos.put("folio", pago.getFolio());
                    datos.put("concepto", pago.getConcepto());
                    datos.put("monto", pago.getMonto());
                    datos.put("estado", pago.getEstado());
                    datos.put("fechaPago", pago.getFechaPago());
                    datos.put("metodoPago", pago.getMetodoPago());
                    return datos;
                })
                .toList();
    }

}
