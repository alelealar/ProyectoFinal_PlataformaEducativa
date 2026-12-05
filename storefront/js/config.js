/**
 * Configuración global del Storefront estático de Portal Nexus.
 * Centraliza la URL base de la API REST, llaves de almacenamiento de sesión y rutas del portal.
 */
(function (global) {
    'use strict';

    const API_BASE = 'http://localhost:8080';

    const STORAGE_KEYS = Object.freeze({
        TOKEN: 'token',
        TOKEN_TYPE: 'tokenType',
        ALUMNO_ID: 'alumnoId',
        NOMBRE_ALUMNO: 'nombreAlumno',
        FOTO_ALUMNO: 'fotoAlumno',
        PERFIL_ALUMNO: 'perfilAlumno',
        REMEMBER_MATRICULA: 'nexusRememberMatricula'
    });

    const ROUTES = Object.freeze({
        INDEX: 'index.html',
        LOGIN: 'login.html',
        INICIO: 'inicio.html',
        CARGA: 'carga-academica.html',
        HORARIO: 'horario.html',
        HISTORIAL: 'historial.html',
        AJUSTES: 'ajustes.html',
        CONTRASENA: 'cambiar-contrasena.html'
    });

    global.API_BASE = API_BASE;
    global.NexusConfig = Object.freeze({
        API_BASE,
        STORAGE_KEYS,
        ROUTES
    });
})(window);
