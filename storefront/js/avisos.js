/**
 * Muestra en inicio.html los últimos 3 avisos dirigidos a alumnos.
 * El backend ya entrega los avisos del más reciente al más antiguo.
 */
document.addEventListener('DOMContentLoaded', cargarAvisos);

const MAXIMO_AVISOS = 3;

async function cargarAvisos() {
    const contenedor = document.getElementById('avisos-contenido');
    if (!contenedor) {
        return;
    }

    try {
        const avisos = await window.NexusApi.get('/api/avisos', { silentError: true });

        if (!avisos || avisos.length === 0) {
            contenedor.innerHTML = `
                <div class="storefront-state-card">
                    <h3>Sin avisos</h3>
                    <p>No hay comunicados recientes.</p>
                </div>
            `;
            return;
        }

        const escapar = window.NexusApi.escapeHtml;
        contenedor.innerHTML = '';

        avisos.slice(0, MAXIMO_AVISOS).forEach(aviso => {
            const tarjeta = document.createElement('article');
            tarjeta.className = 'grid-card';

            const prioridad = aviso.prioridad ? aviso.prioridad.replace(/_/g, ' ') : 'General';
            const fecha = aviso.fechaCreacion ? aviso.fechaCreacion.split('T')[0] : 'Sin fecha';

            tarjeta.innerHTML = `
                <div class="grid-card-header">
                    <div class="grid-icon">
                        <i class="fa-solid fa-bullhorn"></i>
                    </div>

                    <span class="grid-pill">${escapar(prioridad)}</span>
                </div>

                <h4>${escapar(aviso.titulo)}</h4>

                <p>${escapar(aviso.contenido)}</p>

                <p>Fecha: ${escapar(fecha)}</p>
            `;

            contenedor.appendChild(tarjeta);
        });

    } catch (error) {
        contenedor.innerHTML = `
            <div class="storefront-state-card">
                <h3>Error al consultar los avisos</h3>
                <p>No fue posible cargar la información.</p>
            </div>
        `;

        console.error('Error al consultar avisos:', error);
    }
}
