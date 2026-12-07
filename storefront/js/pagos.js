document.addEventListener('DOMContentLoaded', cargarPagos);

// Consultar los pagos del alumno
async function cargarPagos() {
    const contenedor = document.getElementById('pagos-contenido');

    try {
        const pagos = await window.NexusApi.get(
            '/api/alumnos/me/pagos'
        );

        // Verificar si existen pagos registrados
        if (!pagos || pagos.length === 0) {
            contenedor.innerHTML = `
                <div class="storefront-state-card">
                    <h3>Sin pagos registrados</h3>
                    <p>No tienes pagos registrados actualmente.</p>
                </div>
            `;
            return;
        }

        contenedor.innerHTML = '';

        const escapar = window.NexusApi.escapeHtml;

        // Mostrar los pagos
        pagos.forEach(pago => {

            const tarjeta = document.createElement('article');
            tarjeta.className = 'grid-card';

            const monto = Number(pago.monto).toLocaleString('es-MX', {
                style: 'currency',
                currency: 'MXN'
            });

            const color = pago.estado === 'APROBADO'
                ? '#15803d'
                : pago.estado === 'PENDIENTE'
                    ? '#b45309'
                    : '#b91c1c';

            tarjeta.innerHTML = `
                <div class="grid-card-header">
                    <div class="grid-icon">
                        <i class="fa-solid fa-credit-card"></i>
                    </div>

                    <span class="grid-pill" style="color:${color};">
                        ${escapar(pago.estado)}
                    </span>
                </div>

                <h4>${escapar(pago.concepto)}</h4>

                <h3 style="margin: 10px 0; color:${color};">
                    ${escapar(monto)}
                </h3>

                <p>Folio: ${escapar(pago.folio)}</p>

                <p>Fecha: ${escapar(
                    pago.fechaPago
                        ? pago.fechaPago.split('T')[0]
                        : 'Sin fecha'
                )}</p>

                <p>Método: ${escapar(
                    pago.metodoPago
                        ? pago.metodoPago.replace(/_/g, ' ')
                        : 'No registrado'
                )}</p>
            `;

            contenedor.appendChild(tarjeta);
        });

    } catch (error) {
        contenedor.innerHTML = `
            <div class="storefront-state-card">
                <h3>Error al consultar los pagos</h3>
                <p>No fue posible cargar la información.</p>
            </div>
        `;

        console.error('Error al consultar pagos:', error);
    }
}