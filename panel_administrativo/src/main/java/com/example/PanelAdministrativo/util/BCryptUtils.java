package com.example.PanelAdministrativo.util;

import org.mindrot.jbcrypt.BCrypt;

public class BCryptUtils {

    public static String hashContrasena(String contrasena) {
        return BCrypt.hashpw(contrasena, BCrypt.gensalt(12));
    }

    public static boolean verificarContrasena(String contrasena, String contrasenaHash) {
        return BCrypt.checkpw(contrasena, contrasenaHash);
    }

}
