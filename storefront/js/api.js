/**
 * Cliente HTTP centralizado para consumir la API REST de Portal Nexus.
 * Agrega el encabezado Authorization: Bearer, interpreta respuestas ErrorDTO,
 * redirige al login ante respuestas 401 y muestra alertas amigables para 400/403/404/409.
 */
(function (global) {
    'use strict';

    const DEFAULT_STATUS_MESSAGES = Object.freeze({
        400: 'La solicitud contiene datos inválidos. Verifica la información ingresada.',
        401: 'Tu sesión expiró o no es válida. Inicia sesión nuevamente.',
        403: 'No tienes permisos para acceder a este recurso.',
        404: 'No se encontró el recurso solicitado.',
        409: 'Conflicto académico al procesar la operación.',
        422: 'La operación no cumple con las reglas académicas.',
        500: 'Ocurrió un error interno en el servidor. Intenta más tarde.'
    });

    const GENERIC_BACKEND_MESSAGES = new Set([
        'Error en la validacion de datos de entrada',
        'El recurso solicitado no fue encontrado',
        'Violacion en la regla de negocio',
        'Ocurrio un error interno en el servidor',
        'Solicitud mal formada o parametros invalidos'
    ]);

    /**
     * Error estructurado devuelto por el cliente HTTP tras interpretar ErrorDTO.
     */
    class ApiError extends Error {
        /**
         * @param {number} status código HTTP de la respuesta (0 si hubo error de red)
         * @param {string} message mensaje amigable listo para mostrar al usuario
         * @param {string[]} [detalles=[]] lista de detalles técnicos o de validación del backend
         * @param {object|null} [payload=null] cuerpo JSON original si estaba disponible
         */
        constructor(status, message, detalles = [], payload = null) {
            super(message);
            this.name = 'ApiError';
            this.status = status;
            this.detalles = detalles;
            this.payload = payload;
        }
    }

    /**
     * Construye un mensaje legible a partir del contrato ErrorDTO del backend.
     *
     * @param {number} status código HTTP
     * @param {object|null} errorDto cuerpo JSON parseado
     * @returns {string} mensaje amigable para mostrar al usuario
     */
    function buildFriendlyMessage(status, errorDto) {
        const fallback = DEFAULT_STATUS_MESSAGES[status] || 'Ocurrió un error al comunicarse con el servidor.';
        if (!errorDto || typeof errorDto !== 'object') {
            return fallback;
        }

        const detalles = Array.isArray(errorDto.detalles)
            ? errorDto.detalles.filter((item) => typeof item === 'string' && item.trim() !== '')
            : [];
        const mensaje = typeof errorDto.mensaje === 'string' ? errorDto.mensaje.trim() : '';

        if (detalles.length > 0 && (!mensaje || GENERIC_BACKEND_MESSAGES.has(mensaje))) {
            return detalles.join(' ');
        }
        if (mensaje) {
            return mensaje;
        }
        if (detalles.length > 0) {
            return detalles.join(' ');
        }
        return fallback;
    }

    /**
     * Intenta parsear el cuerpo JSON de una respuesta HTTP sin lanzar excepción si viene vacío.
     *
     * @param {Response} response objeto Response de fetch
     * @returns {Promise<object|null>} objeto JSON o null
     */
    async function tryParseJson(response) {
        const contentType = response.headers.get('content-type') || '';
        const text = await response.text();
        if (!text) {
            return null;
        }
        if (contentType.includes('application/json') || text.trim().startsWith('{') || text.trim().startsWith('[')) {
            try {
                return JSON.parse(text);
            } catch (err) {
                return null;
            }
        }
        return null;
    }

    /**
     * Obtiene o crea el contenedor global de alertas amigables del storefront.
     *
     * @param {HTMLElement|null} [customContainer] contenedor específico opcional
     * @returns {HTMLElement} elemento contenedor donde renderizar la alerta
     */
    function resolveAlertContainer(customContainer) {
        if (customContainer instanceof HTMLElement) {
            return customContainer;
        }
        const existing = document.getElementById('api-alert-container');
        if (existing) {
            return existing;
        }
        const created = document.createElement('div');
        created.id = 'api-alert-container';
        created.className = 'storefront-alert-stack';
        created.setAttribute('aria-live', 'polite');
        document.body.appendChild(created);
        return created;
    }

    /**
     * Muestra una alerta amigable y accesible en la interfaz del storefront.
     *
     * @param {string} message texto a mostrar al alumno
     * @param {'error'|'warning'|'success'|'info'} [type='error'] severidad visual
     * @param {HTMLElement|null} [container=null] contenedor destino opcional
     */
    function showAlert(message, type = 'error', container = null) {
        if (!message) {
            return;
        }
        const host = resolveAlertContainer(container);
        host.innerHTML = '';

        const iconByType = {
            error: 'fa-circle-xmark',
            warning: 'fa-triangle-exclamation',
            success: 'fa-circle-check',
            info: 'fa-circle-info'
        };

        const alertEl = document.createElement('div');
        alertEl.className = `storefront-alert storefront-alert--${type}`;
        alertEl.setAttribute('role', 'alert');

        const iconEl = document.createElement('i');
        iconEl.className = `fa-solid ${iconByType[type] || iconByType.error}`;
        iconEl.setAttribute('aria-hidden', 'true');

        const textEl = document.createElement('p');
        textEl.textContent = message;

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'storefront-alert__close';
        closeBtn.setAttribute('aria-label', 'Cerrar alerta');
        closeBtn.innerHTML = '<i class="fa-solid fa-xmark" aria-hidden="true"></i>';
        closeBtn.addEventListener('click', () => {
            alertEl.remove();
        });

        alertEl.appendChild(iconEl);
        alertEl.appendChild(textEl);
        alertEl.appendChild(closeBtn);
        host.appendChild(alertEl);
    }

    /**
     * Limpia las alertas mostradas en el contenedor indicado o en el global.
     *
     * @param {HTMLElement|null} [container=null] contenedor destino opcional
     */
    function clearAlert(container = null) {
        const host = container instanceof HTMLElement
            ? container
            : document.getElementById('api-alert-container');
        if (host) {
            host.innerHTML = '';
        }
    }

    /**
     * Ejecuta una petición HTTP contra la API REST con manejo unificado de JWT y errores.
     *
     * @param {string} endpoint ruta relativa (ej. '/api/clases') o URL absoluta
     * @param {object} [options] opciones de fetch y flags del wrapper
     * @param {boolean} [options.skipAuth=false] omite enviar el header Authorization
     * @param {boolean} [options.skipAuthRedirectOn401=false] evita redirigir al login ante 401 (útil en login.html)
     * @param {boolean} [options.silentError=false] evita mostrar el banner automático de alerta
     * @param {HTMLElement|null} [options.alertContainer=null] contenedor donde renderizar alertas de error
     * @returns {Promise<any>} JSON parseado o null para 204 No Content
     * @throws {ApiError} cuando la respuesta no es 2xx o falla la red
     */
    async function request(endpoint, options = {}) {
        const config = global.NexusConfig;
        const {
            skipAuth = false,
            skipAuthRedirectOn401 = false,
            silentError = false,
            alertContainer = null,
            headers: customHeaders = {},
            body,
            ...fetchOptions
        } = options;

        const url = /^https?:\/\//i.test(endpoint) ? endpoint : `${config.API_BASE}${endpoint}`;
        const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;
        const headers = new Headers(customHeaders);
        if (!headers.has('Accept')) {
            headers.set('Accept', 'application/json');
        }
        if (body !== undefined && !isFormData && !headers.has('Content-Type')) {
            headers.set('Content-Type', 'application/json');
        }

        if (!skipAuth) {
            const token = sessionStorage.getItem(config.STORAGE_KEYS.TOKEN);
            if (token) {
                headers.set('Authorization', `Bearer ${token}`);
            }
        }

        let response;
        try {
            response = await fetch(url, {
                ...fetchOptions,
                headers,
                body: body !== undefined && typeof body === 'object' && !isFormData
                    ? JSON.stringify(body)
                    : body
            });
        } catch (networkErr) {
            const apiErr = new ApiError(
                0,
                'No fue posible conectar con el servidor de Portal Nexus. Verifica que el backend esté activo.'
            );
            if (!silentError) {
                showAlert(apiErr.message, 'error', alertContainer);
            }
            throw apiErr;
        }

        if (response.status === 204) {
            return null;
        }

        const payload = await tryParseJson(response);

        if (!response.ok) {
            const friendlyMessage = buildFriendlyMessage(response.status, payload);
            const detalles = payload && Array.isArray(payload.detalles) ? payload.detalles : [];
            const apiErr = new ApiError(response.status, friendlyMessage, detalles, payload);

            if (response.status === 401 && !skipAuthRedirectOn401) {
                if (global.NexusAuth && typeof global.NexusAuth.handleUnauthorized === 'function') {
                    global.NexusAuth.handleUnauthorized();
                } else {
                    sessionStorage.clear();
                    global.location.replace(`${config.ROUTES.LOGIN}?expired=1`);
                }
                throw apiErr;
            }

            if (!silentError) {
                const severity = response.status === 409 ? 'warning' : 'error';
                showAlert(friendlyMessage, severity, alertContainer);
            }
            throw apiErr;
        }

        return payload;
    }

    /**
     * Escapa caracteres HTML especiales para prevenir inyección al renderizar datos de la API.
     *
     * @param {string|number|null|undefined} value valor a escapar
     * @returns {string} cadena segura para insertar en HTML
     */
    function escapeHtml(value) {
        if (value === null || value === undefined) {
            return '';
        }
        return String(value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    /**
     * Convierte una hora en formato HH:mm o HH:mm:ss a minutos desde medianoche.
     *
     * @param {string|null|undefined} timeValue cadena de hora
     * @returns {number|null} total de minutos o null si no es válida
     */
    function toMinutes(timeValue) {
        if (typeof timeValue !== 'string') {
            return null;
        }
        const match = timeValue.trim().match(/^(\d{1,2}):(\d{2})/);
        if (!match) {
            return null;
        }
        const hours = Number(match[1]);
        const minutes = Number(match[2]);
        if (!Number.isInteger(hours) || !Number.isInteger(minutes) || hours > 23 || minutes > 59) {
            return null;
        }
        return hours * 60 + minutes;
    }

    global.NexusApi = Object.freeze({
        ApiError,
        request,
        get: (endpoint, options = {}) => request(endpoint, { ...options, method: 'GET' }),
        post: (endpoint, body, options = {}) => request(endpoint, { ...options, method: 'POST', body }),
        put: (endpoint, body, options = {}) => request(endpoint, { ...options, method: 'PUT', body }),
        del: (endpoint, options = {}) => request(endpoint, { ...options, method: 'DELETE' }),
        showAlert,
        clearAlert,
        buildFriendlyMessage,
        escapeHtml,
        toMinutes
    });
})(window);
