package com.example.PanelAdministrativo.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.example.PanelAdministrativo.exception.BusinessRuleException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Sube fotos de alumnos y docentes a Cloudinary y devuelve la URL pública.
 */
@Service
public class FotoService {

    private static final long TAMANO_MAXIMO = 2L * 1024 * 1024;
    private static final Set<String> TIPOS_PERMITIDOS = Set.of("image/jpeg", "image/png", "image/webp");
    private static final String CARPETA = "plataforma_educativa/usuarios";

    private final Cloudinary cloudinary;

    public FotoService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    /**
     * Valida y sube la imagen.
     *
     * @param archivo imagen no vacía
     * @return URL segura (https) de la imagen en Cloudinary
     * @throws BusinessRuleException si el archivo no es válido o la subida falla
     */
    public String subirFoto(MultipartFile archivo) {
        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new BusinessRuleException("La foto no puede superar 2 MB.");
        }
        if (!TIPOS_PERMITIDOS.contains(archivo.getContentType())) {
            throw new BusinessRuleException("La foto debe ser JPG, PNG o WEBP.");
        }
        try {
            Map<?, ?> resultado = cloudinary.uploader().upload(archivo.getBytes(),
                    ObjectUtils.asMap("folder", CARPETA, "resource_type", "image"));
            return resultado.get("secure_url").toString();
        } catch (IOException | RuntimeException ex) {
            throw new BusinessRuleException(
                    "No fue posible subir la foto. Revisa las credenciales de Cloudinary en application.properties.");
        }
    }
}
