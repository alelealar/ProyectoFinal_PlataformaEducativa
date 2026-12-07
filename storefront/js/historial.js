document.addEventListener('DOMContentLoaded', cargarHistorial);

// Consultar el historial academico del alumno
async function cargarHistorial() {
    const contenedor = document.getElementById('historial-contenido');

    contenedor.innerHTML = '<p>Cargando historial académico...</p>';

    try {
        const historial = await window.NexusApi.get(
            '/api/alumnos/me/historial'
        );

        // Verificar si el alumno tiene historial
        if (!historial || historial.length === 0) {
            contenedor.innerHTML = `
                <i class="fa-solid fa-clock-rotate-left"></i>
                <h3>Sin historial académico</h3>
                <p>No tienes materias registradas de periodos anteriores.</p>
            `;
            return;
        }

        contenedor.className = 'contenedor-historial';
        contenedor.innerHTML = '';

        const escapar = window.NexusApi.escapeHtml;

        // Mostrar cada materia del historial
        historial.forEach(materia => {
            const tarjeta = document.createElement('article');
            tarjeta.className = 'tarjeta-materia';

            tarjeta.innerHTML = `
                <div class="top-tarjeta-materia">
                    <div class="titulo-materia">
                        <span class="codigo-materia">
                            ${escapar(materia.materiaClave)}
                        </span>

                        <span class="nombre-materia">
                            ${escapar(materia.materiaNombre)}
                        </span>

                        <span>
                            ${escapar(materia.creditos)} créditos
                        </span>
                    </div>

                    <div class="calificacion-materia">
                        <span>Calificación</span>

                        <span class="calificacion">
                            ${escapar(materia.calificacion ?? 'Sin calificación')}
                        </span>

                        <span class="pill-acreditada">
                            ${escapar(materia.estado)}
                        </span>
                    </div>
                </div>

                <div class="bottom-tarjeta-materia">
                    <span class="nombre-maestro">
                        Periodo: ${escapar(materia.periodo)}
                    </span>
                </div>
            `;

            contenedor.appendChild(tarjeta);
        });

    } catch (error) {
        contenedor.className = 'storefront-state-card';

        contenedor.innerHTML = `
            <i class="fa-solid fa-circle-exclamation"></i>
            <h3>Error al consultar el historial</h3>
            <p>No fue posible cargar la información académica.</p>
        `;

        console.error('Error al cargar historial:', error);
    }
}