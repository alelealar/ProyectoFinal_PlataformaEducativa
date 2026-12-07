/**
 * Subida de la foto de perfil del alumno desde ajustes.html.
 * Envía la imagen a POST /api/alumnos/me/foto y actualiza el avatar y la sesión guardada.
 */
(function (global) {
    'use strict';

    const TAMANO_MAXIMO = 2 * 1024 * 1024;
    const TIPOS_PERMITIDOS = ['image/jpeg', 'image/png', 'image/webp'];

    function actualizarAvatares(fotoUrl) {
        const keys = global.NexusConfig.STORAGE_KEYS;
        if (fotoUrl) {
            sessionStorage.setItem(keys.FOTO_ALUMNO, fotoUrl);
        }
        document.querySelectorAll('[data-user-avatar]').forEach((img) => {
            img.src = fotoUrl;
        });
    }

    function init() {
        const boton = document.getElementById('btn-subir-foto');
        const input = document.getElementById('foto-perfil-input');
        const estado = document.getElementById('foto-perfil-estado');
        if (!boton || !input || !estado) {
            return;
        }

        function mostrarEstado(texto, esError) {
            estado.textContent = texto;
            estado.classList.toggle('error', Boolean(esError));
        }

        boton.addEventListener('click', () => input.click());

        input.addEventListener('change', async () => {
            const archivo = input.files && input.files[0];
            input.value = '';
            if (!archivo) {
                return;
            }
            if (!TIPOS_PERMITIDOS.includes(archivo.type)) {
                mostrarEstado('La foto debe ser JPG, PNG o WEBP.', true);
                return;
            }
            if (archivo.size > TAMANO_MAXIMO) {
                mostrarEstado('La foto no puede superar 2 MB.', true);
                return;
            }

            const formData = new FormData();
            formData.append('foto', archivo);

            boton.disabled = true;
            mostrarEstado('Subiendo foto...');
            try {
                const respuesta = await global.NexusApi.post('/api/alumnos/me/foto', formData, { silentError: true });
                actualizarAvatares(respuesta && respuesta.fotoUrl);
                mostrarEstado('Foto de perfil actualizada.');
            } catch (error) {
                mostrarEstado(error.message || 'No fue posible subir la foto.', true);
            } finally {
                boton.disabled = false;
            }
        });
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }
})(window);
