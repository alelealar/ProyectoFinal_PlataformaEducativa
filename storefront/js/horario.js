/**
 * Generación dinámica del Horario Semanal (Lunes a Viernes) en cuadrícula proporcional
 * y vista alterna de lista por día a partir de GET /api/alumnos/me/inscripciones.
 * Reutiliza las clases CSS existentes (.schedule-grid, .event-cell, .week-strip, .timeline).
 */
(function (global) {
    'use strict';

    const WEEK_DAYS = Object.freeze([
        { key: 'LUNES', label: 'Lunes', shortLabel: 'Lun' },
        { key: 'MARTES', label: 'Martes', shortLabel: 'Mar' },
        { key: 'MIERCOLES', label: 'Miércoles', shortLabel: 'Mié' },
        { key: 'JUEVES', label: 'Jueves', shortLabel: 'Jue' },
        { key: 'VIERNES', label: 'Viernes', shortLabel: 'Vie' }
    ]);

    const BLOCK_VARIANTS = Object.freeze([
        { gridClass: 'lab-block', listClass: 'event--lab', iconClass: 'fa-layer-group' },
        { gridClass: 'hybrid-block', listClass: 'event--hybrid', iconClass: 'fa-laptop-code' },
        { gridClass: 'onsite-block', listClass: 'event--onsite', iconClass: 'fa-chalkboard-user' }
    ]);

    const state = {
        inscripciones: [],
        blocks: [],
        selectedDia: 'LUNES',
        selectedClaseId: null,
        activeView: 'grid'
    };

    const escapeHtml = (value) => global.NexusApi.escapeHtml(value);
    const toMinutes = (timeValue) => global.NexusApi.toMinutes(timeValue);

    /**
     * Formatea minutos desde medianoche en formato HH:mm.
     *
     * @param {number} totalMinutes minutos totales desde medianoche
     * @returns {string} hora formateada HH:mm
     */
    function formatMinutes(totalMinutes) {
        const hours = Math.floor(totalMinutes / 60);
        const minutes = totalMinutes % 60;
        return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`;
    }

    /**
     * Aplana las inscripciones activas en bloques horarios tipados con color por asignatura.
     *
     * @param {Array<object>} inscripciones lista de InscripcionAlumnoDTO
     * @returns {{weekBlocks: Array<object>, weekendBlocks: Array<object>}} bloques L-V y fin de semana
     */
    function extractScheduleBlocks(inscripciones) {
        const weekBlocks = [];
        const weekendBlocks = [];
        if (!Array.isArray(inscripciones)) {
            return { weekBlocks, weekendBlocks };
        }

        const dayIndexMap = new Map(WEEK_DAYS.map((day, idx) => [day.key, idx]));

        inscripciones.forEach((ins, classIdx) => {
            if (!ins || !ins.clase || !Array.isArray(ins.clase.horarios)) {
                return;
            }
            const clase = ins.clase;
            const variant = BLOCK_VARIANTS[classIdx % BLOCK_VARIANTS.length];
            const materiaNombre = clase.materiaNombre || clase.nombre || 'Asignatura';
            const materiaClave = clase.materiaClave || clase.clave || '';

            clase.horarios.forEach((h) => {
                if (!h || !h.dia) {
                    return;
                }
                const startMin = toMinutes(h.horaEntrada);
                const endMin = toMinutes(h.horaSalida);
                if (startMin === null || endMin === null || startMin >= endMin) {
                    return;
                }

                const block = {
                    inscripcionId: ins.id,
                    claseId: clase.id,
                    clave: clase.clave || '',
                    nombreGrupo: clase.nombre || '',
                    materiaClave,
                    materiaNombre,
                    creditos: Number.isFinite(clase.creditos) ? clase.creditos : 0,
                    docente: clase.docente || 'Por asignar',
                    dia: h.dia,
                    dayIndex: dayIndexMap.has(h.dia) ? dayIndexMap.get(h.dia) : -1,
                    startMin,
                    endMin,
                    horaInicio: formatMinutes(startMin),
                    horaFin: formatMinutes(endMin),
                    aula: h.aula && h.aula.trim() !== '' ? h.aula.trim() : 'Aula por asignar',
                    variant,
                    clase
                };

                if (block.dayIndex >= 0) {
                    weekBlocks.push(block);
                } else {
                    weekendBlocks.push(block);
                }
            });
        });

        weekBlocks.sort((a, b) => a.startMin - b.startMin || a.dayIndex - b.dayIndex);
        return { weekBlocks, weekendBlocks };
    }

    /**
     * Determina la resolución mínima en minutos necesaria para respetar la duración exacta de cada clase.
     *
     * @param {Array<object>} blocks lista de bloques horarios L-V
     * @returns {number} tamaño de fila en minutos (60, 30 o 15)
     */
    function resolveGridStepMinutes(blocks) {
        const hasNonHourBoundary = blocks.some((b) => (b.startMin % 60 !== 0) || (b.endMin % 60 !== 0));
        if (!hasNonHourBoundary) {
            return 60;
        }
        const hasQuarterHourBoundary = blocks.some((b) => (b.startMin % 30 !== 0) || (b.endMin % 30 !== 0));
        return hasQuarterHourBoundary ? 15 : 30;
    }

    /**
     * Renderiza la cuadrícula semanal Lunes a Viernes reutilizando .schedule-grid y .event-cell.
     * Respeta la duración real mediante grid-row span y deja celdas vacías limpias sin texto falso.
     *
     * @param {HTMLElement} container elemento contenedor (.schedule-grid-card)
     * @param {Array<object>} inscripciones lista de InscripcionAlumnoDTO
     * @param {object} [options] opciones de renderizado
     * @param {boolean} [options.interactive=true] permite hacer clic en bloques para ver detalle
     * @param {number|null} [options.selectedClaseId=null] clase resaltada como activa
     */
    function renderWeeklyGrid(container, inscripciones, options = {}) {
        if (!container) {
            return;
        }
        const { interactive = true, selectedClaseId = null } = options;
        const { weekBlocks, weekendBlocks } = extractScheduleBlocks(inscripciones);

        if (weekBlocks.length === 0 && weekendBlocks.length === 0) {
            container.innerHTML = `
                <div class="storefront-state-card">
                    <i class="fa-regular fa-calendar-days" aria-hidden="true"></i>
                    <h3>Sin clases inscritas en este periodo</h3>
                    <p>Inscribe grupos desde Carga Académica para ver tu horario semanal.</p>
                    <a href="carga-academica.html" class="btn-primary" style="max-width: 240px;">Ir a Carga Académica</a>
                </div>
            `;
            return;
        }

        if (weekBlocks.length === 0) {
            const finSemanaTexto = weekendBlocks
                .map((b) => `${escapeHtml(b.materiaNombre)} (${escapeHtml(b.dia)} ${escapeHtml(b.horaInicio)}–${escapeHtml(b.horaFin)})`)
                .join(' • ');
            container.innerHTML = `
                <div class="storefront-state-card">
                    <i class="fa-regular fa-calendar-check" aria-hidden="true"></i>
                    <h3>Sin sesiones de Lunes a Viernes</h3>
                    <p>Tus materias inscritas tienen horario en fin de semana: ${finSemanaTexto}</p>
                </div>
            `;
            return;
        }

        const stepMinutes = resolveGridStepMinutes(weekBlocks);
        const rowsPerHour = 60 / stepMinutes;
        const minHourStart = Math.floor(Math.min(...weekBlocks.map((b) => b.startMin)) / 60) * 60;
        const maxHourEnd = Math.ceil(Math.max(...weekBlocks.map((b) => b.endMin)) / 60) * 60;
        const totalSlots = Math.max(1, (maxHourEnd - minHourStart) / stepMinutes);
        const slotHeightPx = stepMinutes === 60 ? 64 : (stepMinutes === 30 ? 32 : 18);

        const occupied = new Set();
        const cellsHtml = [];

        // Fila 1: Encabezados Lunes - Viernes
        cellsHtml.push('<div class="grid-cell header-cell time-col-head" style="grid-column: 1; grid-row: 1;">Hora</div>');
        WEEK_DAYS.forEach((day, idx) => {
            cellsHtml.push(
                `<div class="grid-cell header-cell" style="grid-column: ${idx + 2}; grid-row: 1;">${escapeHtml(day.label)}</div>`
            );
        });

        // Columna 1: Etiquetas de bloques de hora reales
        for (let hourMin = minHourStart; hourMin < maxHourEnd; hourMin += 60) {
            const slotOffset = (hourMin - minHourStart) / stepMinutes;
            const rowStart = 2 + slotOffset;
            cellsHtml.push(
                `<div class="grid-cell time-cell" style="grid-column: 1; grid-row: ${rowStart} / span ${rowsPerHour};">${formatMinutes(hourMin)} - ${formatMinutes(hourMin + 60)}</div>`
            );
        }

        // Bloques de clases inscritas respetando duración real
        weekBlocks.forEach((block) => {
            const startSlot = Math.floor((block.startMin - minHourStart) / stepMinutes);
            const endSlot = Math.ceil((block.endMin - minHourStart) / stepMinutes);
            const spanSlots = Math.max(1, endSlot - startSlot);

            let hasCollision = false;
            for (let slot = startSlot; slot < startSlot + spanSlots; slot += 1) {
                if (occupied.has(`${slot}-${block.dayIndex}`)) {
                    hasCollision = true;
                    break;
                }
            }
            if (hasCollision) {
                return;
            }

            for (let slot = startSlot; slot < startSlot + spanSlots; slot += 1) {
                occupied.add(`${slot}-${block.dayIndex}`);
            }

            const isActive = selectedClaseId !== null && selectedClaseId === block.claseId;
            const cellStyle = `grid-column: ${block.dayIndex + 2}; grid-row: ${startSlot + 2} / span ${spanSlots};`;
            const baseClasses = `grid-cell event-cell ${block.variant.gridClass}${interactive ? ' event-cell--interactive' : ''}${isActive ? ' event-cell--active' : ''}`;
            const innerContent = `
                <span class="block-code">${escapeHtml(block.materiaClave)}</span>
                <strong>${escapeHtml(block.materiaNombre)}</strong>
                <small>${escapeHtml(block.horaInicio)}–${escapeHtml(block.horaFin)} • ${escapeHtml(block.aula)}</small>
            `;

            if (interactive) {
                cellsHtml.push(
                    `<button type="button" class="${baseClasses}" style="${cellStyle}" data-clase-id="${escapeHtml(block.claseId)}" aria-label="${escapeHtml(block.materiaNombre)} ${escapeHtml(block.horaInicio)} a ${escapeHtml(block.horaFin)}">${innerContent}</button>`
                );
            } else {
                cellsHtml.push(
                    `<div class="${baseClasses}" style="${cellStyle}" data-clase-id="${escapeHtml(block.claseId)}">${innerContent}</div>`
                );
            }
        });

        // Celdas vacías limpias sin texto falso
        for (let slot = 0; slot < totalSlots; slot += 1) {
            for (let dayIdx = 0; dayIdx < WEEK_DAYS.length; dayIdx += 1) {
                if (!occupied.has(`${slot}-${dayIdx}`)) {
                    cellsHtml.push(
                        `<div class="grid-cell free-cell" style="grid-column: ${dayIdx + 2}; grid-row: ${slot + 2};" aria-hidden="true"></div>`
                    );
                }
            }
        }

        const weekendNoteHtml = weekendBlocks.length > 0
            ? `<p class="user-id" style="margin-top: 12px;">Sesiones adicionales en fin de semana: ${weekendBlocks.map((b) => `${escapeHtml(b.materiaNombre)} (${escapeHtml(b.dia)} ${escapeHtml(b.horaInicio)}–${escapeHtml(b.horaFin)})`).join(' • ')}</p>`
            : '';

        container.innerHTML = `
            <div class="schedule-grid-wrapper">
                <div class="schedule-grid" style="grid-template-rows: auto repeat(${totalSlots}, minmax(${slotHeightPx}px, auto));">
                    ${cellsHtml.join('')}
                </div>
            </div>
            ${weekendNoteHtml}
        `;
    }

    /**
     * Actualiza la tira semanal (L-V) de la vista Lista por Día con conteos reales de clases.
     */
    function renderWeekStrip() {
        const stripEl = document.getElementById('week-strip');
        if (!stripEl) {
            return;
        }

        const countsByDay = new Map(WEEK_DAYS.map((d) => [d.key, 0]));
        state.blocks.forEach((b) => {
            countsByDay.set(b.dia, (countsByDay.get(b.dia) || 0) + 1);
        });

        stripEl.innerHTML = WEEK_DAYS.map((day) => {
            const count = countsByDay.get(day.key) || 0;
            const isSelected = state.selectedDia === day.key;
            const classes = ['day'];
            if (count > 0) {
                classes.push('day--has-events');
            }
            return `
                <li>
                    <button
                        type="button"
                        class="${classes.join(' ')}"
                        data-dia="${day.key}"
                        aria-pressed="${isSelected ? 'true' : 'false'}"
                    >
                        <span>${day.shortLabel}</span>
                        <span class="day__num">${count}</span>
                        <span class="day__dot" aria-hidden="true"></span>
                    </button>
                </li>
            `;
        }).join('');
    }

    /**
     * Renderiza la lista cronológica de clases del día seleccionado en #timeline-dia.
     */
    function renderDayTimeline() {
        const timelineEl = document.getElementById('timeline-dia');
        if (!timelineEl) {
            return;
        }

        const dayBlocks = state.blocks.filter((b) => b.dia === state.selectedDia);
        if (dayBlocks.length === 0) {
            const dayInfo = WEEK_DAYS.find((d) => d.key === state.selectedDia);
            const dayLabel = dayInfo ? dayInfo.label : state.selectedDia;
            timelineEl.innerHTML = `
                <li class="storefront-state-card">
                    <i class="fa-regular fa-calendar" aria-hidden="true"></i>
                    <h3>Sin clases el ${escapeHtml(dayLabel)}</h3>
                    <p>No tienes bloques horarios registrados para este día.</p>
                </li>
            `;
            return;
        }

        timelineEl.innerHTML = dayBlocks.map((block) => {
            const isActive = state.selectedClaseId === block.claseId;
            return `
                <li
                    class="event ${block.variant.listClass} event--interactive${isActive ? ' event--active' : ''}"
                    data-clase-id="${escapeHtml(block.claseId)}"
                    tabindex="0"
                >
                    <p class="event__time">
                        <time>${escapeHtml(block.horaInicio)}</time>
                        <time>${escapeHtml(block.horaFin)}</time>
                    </p>
                    <div class="event__body">
                        <div>
                            <span class="event__code">NRC ${escapeHtml(block.clave)} • ${escapeHtml(block.materiaNombre)}</span>
                            <p class="event__place" style="margin-top: 4px;">
                                <i class="fa-regular fa-building" aria-hidden="true"></i>
                                <span>${escapeHtml(block.aula)}</span>
                            </p>
                        </div>
                        <i aria-hidden="true" class="fa-solid ${block.variant.iconClass}"></i>
                    </div>
                </li>
            `;
        }).join('');
    }

    /**
     * Actualiza la tarjeta lateral con los detalles completos de la clase seleccionada.
     */
    function renderSelectedDetail() {
        const detailEl = document.getElementById('detalle-asignatura');
        if (!detailEl) {
            return;
        }

        const selectedIns = state.inscripciones.find((ins) => ins && ins.clase && ins.clase.id === state.selectedClaseId)
            || state.inscripciones[0];

        if (!selectedIns || !selectedIns.clase) {
            detailEl.innerHTML = `
                <div class="storefront-state-card">
                    <i class="fa-regular fa-rectangle-list" aria-hidden="true"></i>
                    <h3>Sin detalles disponibles</h3>
                    <p>Selecciona una materia inscrita para ver docente, aula y horario completo.</p>
                </div>
            `;
            return;
        }

        const clase = selectedIns.clase;
        const horariosClase = Array.isArray(clase.horarios) ? clase.horarios : [];
        const horariosTexto = horariosClase.length > 0
            ? horariosClase.map((h) => {
                const d = WEEK_DAYS.find((wd) => wd.key === h.dia);
                const dLabel = d ? d.shortLabel : (h.dia || '');
                const startMin = toMinutes(h.horaEntrada);
                const endMin = toMinutes(h.horaSalida);
                return startMin !== null && endMin !== null
                    ? `${dLabel} ${formatMinutes(startMin)}–${formatMinutes(endMin)}`
                    : dLabel;
            }).filter(Boolean).join(' • ')
            : 'Por definir';
        const aulas = Array.from(new Set(
            horariosClase.map((h) => h && h.aula).filter((a) => typeof a === 'string' && a.trim() !== '')
        ));
        const ubicacion = aulas.length > 0 ? aulas.join(' • ') : 'Por asignar';

        detailEl.innerHTML = `
            <div class="detail__head">
                <div>
                    <p class="eyebrow"><i class="fa-solid fa-circle" aria-hidden="true"></i>Detalles de la asignatura</p>
                    <h2 class="detail__title">${escapeHtml(clase.materiaNombre || clase.nombre)} (NRC ${escapeHtml(clase.clave)})</h2>
                </div>
                <span class="chip">${escapeHtml(clase.creditos || 0)} Créditos</span>
            </div>

            <dl class="tile-list">
                <div class="tile">
                    <dt class="tile__label"><i aria-hidden="true" class="fa-regular fa-building"></i>Ubicación</dt>
                    <dd class="tile__value">${escapeHtml(ubicacion)}</dd>
                </div>
                <div class="tile">
                    <dt class="tile__label"><i aria-hidden="true" class="fa-regular fa-clock"></i>Horario completo</dt>
                    <dd class="tile__value">${escapeHtml(horariosTexto)}</dd>
                </div>
            </dl>

            <section class="teacher">
                <span class="teacher__icon" aria-hidden="true"><i class="fa-solid fa-graduation-cap"></i></span>
                <div>
                    <p class="teacher__label">Docente Titular</p>
                    <h3 class="teacher__name">${escapeHtml(clase.docente || 'Docente por asignar')}</h3>
                </div>
            </section>
        `;
    }

    /**
     * Renderiza ambas vistas (cuadrícula semanal y lista por día) con el estado vigente.
     */
    function renderAllScheduleViews() {
        const gridSection = document.getElementById('vista-cuadricula');
        if (gridSection) {
            renderWeeklyGrid(gridSection, state.inscripciones, {
                interactive: true,
                selectedClaseId: state.selectedClaseId
            });
        }
        renderWeekStrip();
        renderDayTimeline();
        renderSelectedDetail();
    }

    /**
     * Cambia entre vista de cuadrícula semanal y vista de lista por día.
     *
     * @param {'grid'|'list'} view vista objetivo
     */
    function switchView(view) {
        state.activeView = view;
        const btnGrid = document.getElementById('btn-view-grid');
        const btnList = document.getElementById('btn-view-list');
        const gridEl = document.getElementById('vista-cuadricula');
        const listEl = document.getElementById('vista-lista');

        const isGrid = view === 'grid';
        if (btnGrid) {
            btnGrid.classList.toggle('is-active', isGrid);
        }
        if (btnList) {
            btnList.classList.toggle('is-active', !isGrid);
        }
        if (gridEl) {
            gridEl.classList.toggle('is-hidden', !isGrid);
        }
        if (listEl) {
            listEl.classList.toggle('is-hidden', isGrid);
        }
    }

    /**
     * Actualiza la cabecera de horario.html con periodo activo, cantidad de materias y créditos.
     *
     * @param {object|null} periodo datos PeriodoActivoDTO
     * @param {object|null} perfil datos AlumnoPerfilDTO
     */
    function renderScheduleHeader(periodo, perfil) {
        const resumenEl = document.getElementById('horario-resumen');
        if (resumenEl) {
            const totalMaterias = state.inscripciones.length;
            const totalCreditos = state.inscripciones.reduce(
                (sum, ins) => sum + (ins && ins.clase && Number.isFinite(ins.clase.creditos) ? ins.clase.creditos : 0),
                0
            );
            const periodoLabel = periodo && periodo.nombrePeriodo ? `Periodo ${periodo.nombrePeriodo}` : 'Periodo activo';
            resumenEl.textContent = `${periodoLabel} • ${totalMaterias} ${totalMaterias === 1 ? 'asignatura inscrita' : 'asignaturas inscritas'} (${totalCreditos} Créditos)`;
        }

        if (perfil) {
            const nombreCompleto = [perfil.nombre, perfil.apellidoPaterno].filter(Boolean).join(' ').trim();
            if (nombreCompleto) {
                document.querySelectorAll('[data-user-name]').forEach((el) => {
                    el.textContent = nombreCompleto;
                });
            }
        }
    }

    /**
     * Consulta GET /api/alumnos/me/inscripciones y renderiza el horario semanal completo.
     */
    async function loadSchedule() {
        const alertContainer = document.getElementById('api-alert-container');
        try {
            const [inscripciones, periodo, perfil] = await Promise.all([
                global.NexusApi.get('/api/alumnos/me/inscripciones', { alertContainer }),
                global.NexusApi.get('/api/periodos/activo', { silentError: true }).catch(() => null),
                global.NexusApi.get('/api/alumnos/me', { silentError: true }).catch(() => null)
            ]);

            state.inscripciones = Array.isArray(inscripciones) ? inscripciones : [];
            const { weekBlocks } = extractScheduleBlocks(state.inscripciones);
            state.blocks = weekBlocks;

            if (weekBlocks.length > 0 && !weekBlocks.some((b) => b.dia === state.selectedDia)) {
                state.selectedDia = weekBlocks[0].dia;
            }
            if (state.inscripciones.length > 0 && state.inscripciones[0].clase) {
                state.selectedClaseId = state.inscripciones[0].clase.id;
            } else {
                state.selectedClaseId = null;
            }

            renderScheduleHeader(periodo, perfil);
            renderAllScheduleViews();
        } catch (err) {
            const gridSection = document.getElementById('vista-cuadricula');
            if (gridSection) {
                gridSection.innerHTML = `
                    <div class="storefront-state-card">
                        <i class="fa-solid fa-triangle-exclamation" aria-hidden="true"></i>
                        <h3>No fue posible cargar tu horario</h3>
                        <p>${escapeHtml((err && err.message) || 'Ocurrió un error al consultar tus inscripciones.')}</p>
                    </div>
                `;
            }
        }
    }

    /**
     * Conecta los controles de horario.html (cambio de vista, días y selección de detalle).
     */
    function bindScheduleControls() {
        const btnGrid = document.getElementById('btn-view-grid');
        const btnList = document.getElementById('btn-view-list');
        const weekStrip = document.getElementById('week-strip');
        const timeline = document.getElementById('timeline-dia');
        const gridSection = document.getElementById('vista-cuadricula');

        if (btnGrid) {
            btnGrid.addEventListener('click', () => switchView('grid'));
        }
        if (btnList) {
            btnList.addEventListener('click', () => switchView('list'));
        }
        if (weekStrip) {
            weekStrip.addEventListener('click', (event) => {
                const dayBtn = event.target && event.target.closest ? event.target.closest('[data-dia]') : null;
                if (!dayBtn) {
                    return;
                }
                state.selectedDia = dayBtn.getAttribute('data-dia');
                renderWeekStrip();
                renderDayTimeline();
            });
        }
        if (timeline) {
            timeline.addEventListener('click', (event) => {
                const item = event.target && event.target.closest ? event.target.closest('[data-clase-id]') : null;
                if (!item) {
                    return;
                }
                state.selectedClaseId = Number(item.getAttribute('data-clase-id'));
                renderDayTimeline();
                renderSelectedDetail();
            });
        }
        if (gridSection) {
            gridSection.addEventListener('click', (event) => {
                const cell = event.target && event.target.closest ? event.target.closest('[data-clase-id]') : null;
                if (!cell) {
                    return;
                }
                state.selectedClaseId = Number(cell.getAttribute('data-clase-id'));
                renderAllScheduleViews();
                switchView('list');
                const block = state.blocks.find((b) => b.claseId === state.selectedClaseId);
                if (block) {
                    state.selectedDia = block.dia;
                    renderWeekStrip();
                    renderDayTimeline();
                }
            });
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        if (document.getElementById('vista-cuadricula')) {
            bindScheduleControls();
            loadSchedule();
        }
    });

    global.NexusHorario = Object.freeze({
        WEEK_DAYS,
        extractScheduleBlocks,
        renderWeeklyGrid,
        switchView,
        loadSchedule
    });
})(window);
