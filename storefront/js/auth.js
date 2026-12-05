/**
 * Gestión de autenticación JWT, guardia de rutas privadas y cierre de sesión
 * para el Storefront estático de Portal Nexus.
 */
(function (global) {
    'use strict';

    /**
     * Decodifica el payload de un JWT sin verificar firma (solo para lectura de expiración en cliente).
     *
     * @param {string} token cadena JWT en formato header.payload.signature
     * @returns {object|null} objeto con los claims o null si el formato no es válido
     */
    function decodeJwtPayload(token) {
        if (typeof token !== 'string') {
            return null;
        }
        const parts = token.split('.');
        if (parts.length !== 3 || !parts[1]) {
            return null;
        }
        try {
            const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
            const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
            const json = decodeURIComponent(
                atob(padded)
                    .split('')
                    .map((c) => `%${(`00${c.charCodeAt(0).toString(16)}`).slice(-2)}`)
                    .join('')
            );
            return JSON.parse(json);
        } catch (err) {
            return null;
        }
    }

    /**
     * Obtiene el token almacenado en sessionStorage.
     *
     * @returns {string|null} token JWT o null
     */
    function getToken() {
        const key = global.NexusConfig.STORAGE_KEYS.TOKEN;
        const token = sessionStorage.getItem(key);
        return token && token.trim() !== '' ? token.trim() : null;
    }

    /**
     * Determina si un token JWT ya expiró según su claim {@code exp}.
     *
     * @param {string|null} token token JWT
     * @returns {boolean} {@code true} si existe claim exp y la hora actual lo superó
     */
    function isTokenExpired(token) {
        const payload = decodeJwtPayload(token);
        if (!payload || typeof payload.exp !== 'number') {
            return false;
        }
        const nowInSeconds = Math.floor(Date.now() / 1000);
        return payload.exp <= nowInSeconds;
    }

    /**
     * Verifica si existe una sesión autenticada vigente en {@code sessionStorage}.
     *
     * @returns {boolean} {@code true} si hay token vigente
     */
    function isAuthenticated() {
        const token = getToken();
        if (!token) {
            return false;
        }
        if (isTokenExpired(token)) {
            clearSession();
            return false;
        }
        return true;
    }

    /**
     * Limpia por completo los datos de sesión en {@code sessionStorage}.
     */
    function clearSession() {
        sessionStorage.clear();
    }

    /**
     * Guarda la sesión devuelta por {@code POST /api/sesiones} en {@code sessionStorage}.
     *
     * @param {object} sesionDto respuesta SesionDTO del backend
     */
    function saveSession(sesionDto) {
        const keys = global.NexusConfig.STORAGE_KEYS;
        if (sesionDto && sesionDto.token) {
            sessionStorage.setItem(keys.TOKEN, sesionDto.token);
        }
        if (sesionDto && sesionDto.tipo) {
            sessionStorage.setItem(keys.TOKEN_TYPE, sesionDto.tipo);
        }
        if (sesionDto && sesionDto.alumnoId !== undefined && sesionDto.alumnoId !== null) {
            sessionStorage.setItem(keys.ALUMNO_ID, String(sesionDto.alumnoId));
        }
        if (sesionDto && sesionDto.nombre) {
            sessionStorage.setItem(keys.NOMBRE_ALUMNO, sesionDto.nombre);
        }
        if (sesionDto && sesionDto.fotoUrl) {
            sessionStorage.setItem(keys.FOTO_ALUMNO, sesionDto.fotoUrl);
        }
    }

    /**
     * Guardia de rutas privadas: debe ejecutarse en el {@code <head>} antes de pintar la vista.
     * Redirige inmediatamente a {@code login.html} si no hay token o ya expiró.
     *
     * @returns {boolean} {@code true} si el alumno está autenticado
     */
    function requireAuth() {
        if (!isAuthenticated()) {
            clearSession();
            global.location.replace(global.NexusConfig.ROUTES.LOGIN);
            return false;
        }
        return true;
    }

    /**
     * Redirige al inicio cuando un alumno ya autenticado abre {@code login.html}.
     */
    function redirectIfAuthenticated() {
        if (isAuthenticated()) {
            global.location.replace(global.NexusConfig.ROUTES.INICIO);
        }
    }

    /**
     * Maneja respuestas HTTP 401 limpiando la sesión y enviando al alumno al login.
     */
    function handleUnauthorized() {
        clearSession();
        global.location.replace(`${global.NexusConfig.ROUTES.LOGIN}?expired=1`);
    }

    /**
     * Cierra la sesión limpiando {@code sessionStorage} y regresando a {@code login.html}.
     */
    function logout() {
        clearSession();
        global.location.replace(global.NexusConfig.ROUTES.LOGIN);
    }

    /**
     * Autentica al alumno contra {@code POST /api/sesiones} y guarda su JWT en {@code sessionStorage}.
     *
     * @param {string} matricula matrícula institucional de 10 dígitos
     * @param {string} contrasena contraseña del alumno
     * @returns {Promise<object>} datos de sesión devueltos por el backend
     */
    async function login(matricula, contrasena) {
        const sesion = await global.NexusApi.post(
            '/api/sesiones',
            { matricula, contrasena },
            {
                skipAuth: true,
                skipAuthRedirectOn401: true,
                silentError: true
            }
        );
        saveSession(sesion);
        return sesion;
    }

    /**
     * Inicializa el comportamiento común del encabezado en vistas privadas:
     * muestra el nombre almacenado del alumno y conecta botones de cierre de sesión.
     */
    function initShell() {
        const keys = global.NexusConfig.STORAGE_KEYS;
        const nombreGuardado = sessionStorage.getItem(keys.NOMBRE_ALUMNO);
        if (nombreGuardado) {
            document.querySelectorAll('[data-user-name]').forEach((el) => {
                el.textContent = nombreGuardado;
            });
            const fotoGuardada = sessionStorage.getItem(keys.FOTO_ALUMNO);
            document.querySelectorAll('[data-user-avatar]').forEach((img) => {
                const encoded = encodeURIComponent(nombreGuardado);
                img.src = fotoGuardada || `https://ui-avatars.com/api/?name=${encoded}&background=3182CE&color=fff`;
                img.alt = nombreGuardado;
            });
        }

        document.querySelectorAll('[data-action="logout"], #logout').forEach((btn) => {
            btn.addEventListener('click', (event) => {
                event.preventDefault();
                logout();
            });
        });
    }

    /**
     * Inicializa el formulario de acceso en {@code login.html}.
     */
    function initLoginPage() {
        const form = document.getElementById('login-form');
        if (!form) {
            return;
        }

        redirectIfAuthenticated();

        const config = global.NexusConfig;
        const matriculaInput = document.getElementById('student-id');
        const passwordInput = document.getElementById('password');
        const rememberCheckbox = form.querySelector('input[name="remember"]');
        const togglePasswordBtn = form.querySelector('.input-action');
        const errorBox = document.getElementById('login-error');
        const submitBtn = form.querySelector('button[type="submit"]');

        const savedMatricula = localStorage.getItem(config.STORAGE_KEYS.REMEMBER_MATRICULA);
        if (savedMatricula && matriculaInput) {
            matriculaInput.value = savedMatricula;
            if (rememberCheckbox) {
                rememberCheckbox.checked = true;
            }
        }

        const params = new URLSearchParams(global.location.search);
        if (params.get('expired') === '1' && errorBox) {
            errorBox.textContent = 'Tu sesión expiró. Inicia sesión nuevamente.';
            errorBox.hidden = false;
        }

        if (togglePasswordBtn && passwordInput) {
            togglePasswordBtn.addEventListener('click', () => {
                const isPassword = passwordInput.type === 'password';
                passwordInput.type = isPassword ? 'text' : 'password';
                const icon = togglePasswordBtn.querySelector('i');
                if (icon) {
                    icon.className = isPassword ? 'fa-regular fa-eye-slash' : 'fa-regular fa-eye';
                }
                togglePasswordBtn.setAttribute(
                    'aria-label',
                    isPassword ? 'Ocultar contraseña' : 'Mostrar contraseña'
                );
            });
        }

        function showInlineError(mensaje) {
            if (!errorBox) {
                return;
            }
            errorBox.textContent = mensaje;
            errorBox.hidden = false;
        }

        form.addEventListener('submit', async (event) => {
            event.preventDefault();
            if (errorBox) {
                errorBox.hidden = true;
            }

            const matricula = matriculaInput ? matriculaInput.value.trim() : '';
            const contrasena = passwordInput ? passwordInput.value : '';

            if (!/^\d{10}$/.test(matricula) || contrasena.trim() === '') {
                showInlineError('Ingresa tu matrícula de 10 dígitos y tu contraseña.');
                return;
            }

            if (rememberCheckbox && rememberCheckbox.checked) {
                localStorage.setItem(config.STORAGE_KEYS.REMEMBER_MATRICULA, matricula);
            } else {
                localStorage.removeItem(config.STORAGE_KEYS.REMEMBER_MATRICULA);
            }

            submitBtn.disabled = true;
            try {
                await login(matricula, contrasena);
                global.location.replace(config.ROUTES.INICIO);
            } catch (err) {
                const message = err && err.status === 401
                    ? 'Matrícula o contraseña incorrectas.'
                    : (err && err.message) || 'No se pudo iniciar sesión. Intenta más tarde.';
                showInlineError(message);
            } finally {
                submitBtn.disabled = false;
            }
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        if (document.getElementById('login-form')) {
            initLoginPage();
        } else {
            initShell();
        }
    });

    global.NexusAuth = Object.freeze({
        getToken,
        isAuthenticated,
        clearSession,
        saveSession,
        requireAuth,
        redirectIfAuthenticated,
        handleUnauthorized,
        login,
        logout,
        initShell,
        initLoginPage
    });
})(window);
