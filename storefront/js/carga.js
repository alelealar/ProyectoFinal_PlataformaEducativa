/**
 * Lógica de oferta académica, agrupación por materia, búsqueda por texto,
 * filtro de disponibilidad y contador dinámico de grupos con cupo en Carga Académica.
 */
(function (global) {
    'use strict';

    const MAX_CREDITOS_PERIODO = 36;

    const DIAS_CORTOS = Object.freeze({
        LUNES: 'Lun',
        MARTES: 'Mar',
        MIERCOLES: 'Mié',
        JUEVES: 'Jue',
        VIERNES: 'Vie',
        SABADO: 'Sáb',
        DOMINGO: 'Dom'
    });

    const state = {
        clases: [],
        materiasAgrupadas: [],
        enrolledClaseIds: new Set(),
        searchQuery: '',
        availabilityFilter: 'todas'
    };

    /**
     * Normaliza texto removiendo acentos y convirtiendo a minúsculas para búsquedas flexibles.
     *
     * @param {string|null|undefined} text cadena original
     * @returns {string} cadena normalizada sin acentos
     */
    function normalizeText(text) {
        if (typeof text !== 'string') {
            return '';
        }
        return text
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .trim()
            .toLowerCase();
    }

    /**
     * Escapa caracteres especiales HTML para evitar inyección al renderizar datos de la API.
     *
     * @param {string|number|null|undefined} value valor a escapar
     * @returns {string} texto seguro para HTML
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
     * Formatea una hora recibida como HH:mm:ss a HH:mm.
     *
     * @param {string|null|undefined} timeValue cadena de hora ISO local
     * @returns {string} hora resumida en formato HH:mm
     */
    function formatTime(timeValue) {
        if (!timeValue || typeof timeValue !== 'string') {
            return '--:--';
        }
        return timeValue.slice(0, 5);
    }

    /**
     * Formatea la lista de bloques horarios de una clase agrupando días con el mismo rango de horas.
     *
     * @param {Array<{dia: string, horaEntrada: string, horaSalida: string, aula: string}>} horarios bloques de horario
     * @returns {{horarioTexto: string, aulaTexto: string}} texto legible de horario y aula(s)
     */
    function formatHorarios(horarios) {
        if (!Array.isArray(horarios) || horarios.length === 0) {
            return {
                horarioTexto: 'Horario por definir',
                aulaTexto: 'Aula por asignar'
            };
        }

        const bloquesPorRango = new Map();
        const aulas = new Set();

        horarios.forEach((h) => {
            if (!h) {
                return;
            }
            const diaCorto = DIAS_CORTOS[h.dia] || h.dia || '';
            const rango = `${formatTime(h.horaEntrada)} – ${formatTime(h.horaSalida)}`;
            if (!bloquesPorRango.has(rango)) {
                bloquesPorRango.set(rango, []);
            }
            if (diaCorto) {
                bloquesPorRango.get(rango).push(diaCorto);
            }
            if (h.aula && h.aula.trim() !== '') {
                aulas.add(h.aula.trim());
            }
        });

        const partesHorario = [];
        bloquesPorRango.forEach((dias, rango) => {
            const diasTexto = dias.join(', ');
            partesHorario.push(diasTexto ? `${diasTexto} ${rango} hrs` : `${rango} hrs`);
        });

        return {
            horarioTexto: partesHorario.length > 0 ? partesHorario.join(' • ') : 'Horario por definir',
            aulaTexto: aulas.size > 0 ? Array.from(aulas).join(' • ') : 'Aula por asignar'
        };
    }

    /**
     * Agrupa los grupos devueltos por GET /api/clases bajo su materia correspondiente.
     *
     * @param {Array<object>} clases lista plana de ClaseCatalogoDTO
     * @returns {Array<object>} lista de materias agrupadas con sus grupos y seriación
     */
    function groupClassesByMateria(clases) {
        if (!Array.isArray(clases) || clases.length === 0) {
            return [];
        }

        const gruposMap = new Map();
        clases.forEach((clase) => {
            if (!clase) {
                return;
            }
            const clave = clase.materiaClave || `CLASE-${clase.id}`;
            const nombre = clase.materiaNombre || clase.nombre || 'Materia sin nombre';
            const groupKey = `${clave}::${nombre}`;

            if (!gruposMap.has(groupKey)) {
                gruposMap.set(groupKey, {
                    clave,
                    nombre,
                    creditos: Number.isFinite(clase.creditos) ? clase.creditos : 0,
                    prerrequisitos: Array.isArray(clase.prerrequisitos) ? clase.prerrequisitos : [],
                    estadoSeriacion: clase.estadoSeriacion || 'SIN_PRERREQUISITOS',
                    grupos: []
                });
            }

            gruposMap.get(groupKey).grupos.push(clase);
        });

        return Array.from(gruposMap.values()).sort((a, b) => a.clave.localeCompare(b.clave, 'es'));
    }

    /**
     * Evalúa si un grupo y su materia coinciden con la búsqueda de texto actual.
     *
     * @param {object} materia materia agrupada
     * @param {object} grupo objeto ClaseCatalogoDTO
     * @param {string} normalizedQuery término de búsqueda normalizado
     * @returns {boolean} {@code true} si hay coincidencia
     */
    function matchesSearch(materia, grupo, normalizedQuery) {
        if (!normalizedQuery) {
            return true;
        }
        const aulas = Array.isArray(grupo.horarios)
            ? grupo.horarios.map((h) => (h && h.aula) || '').join(' ')
            : '';

        const searchable = normalizeText(
            `${materia.clave} ${materia.nombre} ${grupo.clave || ''} ${grupo.nombre || ''} ${grupo.docente || ''} ${aulas}`
        );
        return searchable.includes(normalizedQuery);
    }

    /**
     * Evalúa si un grupo cumple con el filtro de disponibilidad seleccionado.
     *
     * @param {object} materia materia agrupada
     * @param {object} grupo objeto ClaseCatalogoDTO
     * @param {string} filterValue filtro activo ('todas'|'con-cupo'|'disponibles'|'sin-cupo')
     * @returns {boolean} {@code true} si pasa el filtro
     */
    function matchesAvailabilityFilter(materia, grupo, filterValue) {
        const tieneCupo = (grupo.cupoDisponible || 0) > 0;
        switch (filterValue) {
            case 'con-cupo':
                return tieneCupo;
            case 'disponibles':
                return tieneCupo && materia.estadoSeriacion !== 'BLOQUEADA';
            case 'sin-cupo':
                return !tieneCupo;
            case 'todas':
            default:
                return true;
        }
    }

    /**
     * Calcula contadores globales y filtrados para actualizar pills y barra resumen.
     *
     * @param {Array<object>} materiasAgrupadas todas las materias del periodo
     * @param {Array<{materia: object, grupos: Array<object>}>} materiasFiltradas materias tras aplicar búsqueda/filtro
     * @returns {object} métricas del catálogo
     */
    function computeCounters(materiasAgrupadas, materiasFiltradas) {
        let totalGrupos = 0;
        let totalConCupo = 0;
        let totalDisponiblesParaMi = 0;
        let totalSinCupo = 0;

        materiasAgrupadas.forEach((materia) => {
            const bloqueada = materia.estadoSeriacion === 'BLOQUEADA';
            materia.grupos.forEach((grupo) => {
                totalGrupos += 1;
                if ((grupo.cupoDisponible || 0) > 0) {
                    totalConCupo += 1;
                    if (!bloqueada) {
                        totalDisponiblesParaMi += 1;
                    }
                } else {
                    totalSinCupo += 1;
                }
            });
        });

        let gruposVisibles = 0;
        let gruposVisiblesConCupo = 0;
        materiasFiltradas.forEach((item) => {
            item.grupos.forEach((grupo) => {
                gruposVisibles += 1;
                if ((grupo.cupoDisponible || 0) > 0) {
                    gruposVisiblesConCupo += 1;
                }
            });
        });

        return {
            totalMaterias: materiasAgrupadas.length,
            totalGrupos,
            totalConCupo,
            totalDisponiblesParaMi,
            totalSinCupo,
            materiasVisibles: materiasFiltradas.length,
            gruposVisibles,
            gruposVisiblesConCupo
        };
    }

    /**
     * Actualiza las etiquetas de los filtros y el contador dinámico de grupos con cupo.
     *
     * @param {object} metrics métricas calculadas por {@link computeCounters}
     */
    function updateFilterAndCounterUI(metrics) {
        const labels = {
            todas: `Todas (${metrics.totalGrupos})`,
            'con-cupo': `Con cupo (${metrics.totalConCupo})`,
            disponibles: `Disponibles (${metrics.totalDisponiblesParaMi})`,
            'sin-cupo': `Sin cupo (${metrics.totalSinCupo})`
        };

        Object.entries(labels).forEach(([filterKey, text]) => {
            const labelEl = document.querySelector(`[data-filter-label="${filterKey}"]`);
            if (labelEl) {
                labelEl.textContent = text;
            }
        });

        const counterEl = document.getElementById('contador-grupos-cupo');
        if (counterEl) {
            if (metrics.totalGrupos === 0) {
                counterEl.innerHTML = '<span>No hay grupos ofertados en el periodo escolar activo.</span>';
                return;
            }
            counterEl.innerHTML = `
                <span>
                    Mostrando <strong>${metrics.materiasVisibles}</strong> ${metrics.materiasVisibles === 1 ? 'materia' : 'materias'}
                    (${metrics.gruposVisibles} ${metrics.gruposVisibles === 1 ? 'grupo' : 'grupos'})
                </span>
                <span>
                    <strong>${metrics.gruposVisiblesConCupo}</strong> con cupo en vista •
                    <strong>${metrics.totalConCupo}</strong> de <strong>${metrics.totalGrupos}</strong> grupos con cupo en el periodo
                </span>
            `;
        }
    }

    /**
     * Renderiza el HTML de una tarjeta de grupo individual reflejando cupos y horarios reales.
     *
     * @param {object} materia materia padre
     * @param {object} grupo objeto ClaseCatalogoDTO
     * @returns {string} HTML de la tarjeta del grupo
     */
    function renderGroupCard(materia, grupo) {
        const cupoMaximo = Math.max(grupo.cupoMaximo || 0, 0);
        const cupoDisponible = Math.max(grupo.cupoDisponible || 0, 0);
        const ocupados = Math.max(cupoMaximo - cupoDisponible, 0);
        const porcentaje = cupoMaximo > 0 ? Math.min(100, Math.round((ocupados / cupoMaximo) * 100)) : 100;

        const estaInscrito = state.enrolledClaseIds.has(grupo.id);
        const bloqueadaPorSeriacion = materia.estadoSeriacion === 'BLOQUEADA';
        const sinCupo = cupoDisponible <= 0;
        const disabled = bloqueadaPorSeriacion || sinCupo || estaInscrito;

        const { horarioTexto, aulaTexto } = formatHorarios(grupo.horarios);
        const docenteTexto = grupo.docente && grupo.docente.trim() !== ''
            ? grupo.docente
            : 'Docente por asignar';

        let statusPillHtml = '<span class="status-pill-gray">Disponible</span>';
        if (estaInscrito) {
            statusPillHtml = '<span class="status-pill-blue">Inscrito</span>';
        } else if (bloqueadaPorSeriacion) {
            statusPillHtml = '<span class="badge-status-locked">Bloqueada</span>';
        } else if (sinCupo) {
            statusPillHtml = '<span class="badge-status-locked">Sin cupo</span>';
        }

        const cardClasses = ['grupo-card'];
        if (estaInscrito) {
            cardClasses.push('grupo-selected');
        }
        if (disabled && !estaInscrito) {
            cardClasses.push('grupo-card--disabled');
        }

        const radioId = `grupo-${grupo.id}`;
        const radioName = `materia_${escapeHtml(materia.clave)}`;

        return `
            <article class="${cardClasses.join(' ')}" data-clase-id="${escapeHtml(grupo.id)}">
                <div class="grupo-header">
                    <label for="${escapeHtml(radioId)}" class="grupo-title">
                        <input
                            type="radio"
                            id="${escapeHtml(radioId)}"
                            name="${radioName}"
                            value="${escapeHtml(grupo.id)}"
                            class="grupo-radio"
                            ${estaInscrito ? 'checked' : ''}
                            ${disabled ? 'disabled' : ''}
                        >
                        <span class="custom-radio">
                            <i class="fa-solid ${disabled && !estaInscrito ? 'fa-lock' : 'fa-check'}" aria-hidden="true"></i>
                        </span>
                        <div class="grupo-info-text">
                            <h4>${escapeHtml(grupo.nombre || `Grupo ${grupo.clave}`)}</h4>
                            <span class="nrc">NRC ${escapeHtml(grupo.clave)}</span>
                        </div>
                    </label>
                    ${statusPillHtml}
                </div>

                <ul class="grupo-info-list">
                    <li><i class="fa-solid fa-graduation-cap" aria-hidden="true"></i> ${escapeHtml(docenteTexto)}</li>
                    <li><i class="fa-regular fa-clock" aria-hidden="true"></i> ${escapeHtml(horarioTexto)}</li>
                    <li><i class="fa-solid fa-city" aria-hidden="true"></i> ${escapeHtml(aulaTexto)}</li>
                </ul>

                <div class="cupos-box">
                    <div class="cupos-labels">
                        <span>Capacidad: <strong>${ocupados} / ${cupoMaximo} cupos</strong></span>
                        <strong>${cupoDisponible} ${cupoDisponible === 1 ? 'libre' : 'libres'}</strong>
                    </div>
                    <div class="cupos-bar">
                        <div class="cupos-fill" style="width: ${porcentaje}%;"></div>
                    </div>
                </div>
            </article>
        `;
    }

    /**
     * Renderiza el acordeón de una materia con sus prerrequisitos, estado de seriación y grupos filtrados.
     *
     * @param {object} materia materia agrupada
     * @param {Array<object>} gruposVisibles grupos visibles para el filtro actual
     * @param {boolean} isOpen determina si el bloque inicia expandido
     * @returns {string} HTML del bloque {@code <details class="materia-item">}
     */
    function renderMateriaCard(materia, gruposVisibles, isOpen) {
        const esBloqueada = materia.estadoSeriacion === 'BLOQUEADA';
        const esCumplida = materia.estadoSeriacion === 'CUMPLIDA';
        const tieneInscrita = gruposVisibles.some((g) => state.enrolledClaseIds.has(g.id));
        const gruposConCupo = gruposVisibles.filter((g) => (g.cupoDisponible || 0) > 0).length;

        const faltantes = materia.prerrequisitos.filter((p) => p && !p.aprobado);
        const faltantesTexto = faltantes
            .map((p) => (p.clave ? `${p.clave} ${p.nombre || ''}`.trim() : (p.nombre || '')))
            .filter(Boolean)
            .join(', ');

        let estadoBadgeHtml = '';
        if (tieneInscrita) {
            estadoBadgeHtml = '<span class="badge-status-selected"><i class="fa-regular fa-circle-check" aria-hidden="true"></i> Inscrita</span>';
        } else if (esBloqueada) {
            estadoBadgeHtml = '<span class="badge-status-locked"><i class="fa-solid fa-lock" aria-hidden="true"></i> Bloqueada por Seriación</span>';
        }

        let subtituloHtml = '<p class="materia-area">Tocar para ver horarios y disponibilidad</p>';
        if (esBloqueada && faltantesTexto) {
            subtituloHtml = `<p class="prereq-missing-text"><i class="fa-solid fa-circle-xmark" aria-hidden="true"></i> Prerrequisito pendiente: ${escapeHtml(faltantesTexto)}</p>`;
        }

        let seriacionSubHeaderHtml = '<span>Sin prerrequisitos obligatorios</span>';
        if (esCumplida) {
            seriacionSubHeaderHtml = '<span class="req-link"><i class="fa-solid fa-check" aria-hidden="true"></i> Prerrequisito Cumplido</span>';
        } else if (esBloqueada) {
            seriacionSubHeaderHtml = '<span class="prereq-missing-text"><i class="fa-solid fa-lock" aria-hidden="true"></i> Seriación pendiente</span>';
        }

        let lockBoxHtml = '';
        if (esBloqueada) {
            const listaPrereqsHtml = materia.prerrequisitos.map((prereq) => {
                const label = prereq.clave
                    ? `${prereq.clave} — ${prereq.nombre || ''}`
                    : (prereq.nombre || 'Prerrequisito');
                const cls = prereq.aprobado ? 'prereq-item--ok' : 'prereq-item--missing';
                const status = prereq.aprobado ? 'Aprobada' : 'Pendiente';
                return `<li class="${cls}">${escapeHtml(label)} (${status})</li>`;
            }).join('');

            lockBoxHtml = `
                <div class="prereq-lock-box">
                    <i class="fa-solid fa-shield-halved lock-icon" aria-hidden="true"></i>
                    <div>
                        <h4>Asignatura Bloqueada por Seriación</h4>
                        <p>Debes aprobar los siguientes prerrequisitos antes de inscribir esta materia:</p>
                        <ul class="prereq-list">${listaPrereqsHtml}</ul>
                    </div>
                </div>
            `;
        }

        const groupsHtml = gruposVisibles.map((grupo) => renderGroupCard(materia, grupo)).join('');

        return `
            <details class="materia-item ${esBloqueada ? 'materia-bloqueada' : ''}" ${isOpen ? 'open' : ''}>
                <summary class="materia-header">
                    <div class="header-content">
                        <div class="materia-tags">
                            <span class="code-tag">${escapeHtml(materia.clave)}</span>
                            <span class="credits-tag">${escapeHtml(materia.creditos)} Créditos</span>
                            ${estadoBadgeHtml}
                        </div>
                        <h3>${escapeHtml(materia.nombre)}</h3>
                        ${subtituloHtml}
                    </div>
                    <span class="toggle-btn" aria-hidden="true">
                        <i class="fa-solid fa-chevron-down"></i>
                    </span>
                </summary>

                <div class="materia-details-body">
                    <div class="materia-sub-header">
                        <span>Secciones ofertadas (${gruposVisibles.length}) • ${gruposConCupo} con cupo</span>
                        ${seriacionSubHeaderHtml}
                    </div>
                    ${lockBoxHtml}
                    ${groupsHtml}
                </div>
            </details>
        `;
    }

    /**
     * Filtra y renderiza el catálogo completo en el DOM a partir del estado actual.
     */
    function renderCatalog() {
        const container = document.getElementById('catalogo-materias');
        if (!container) {
            return;
        }

        const normalizedQuery = normalizeText(state.searchQuery);
        const materiasFiltradas = [];

        state.materiasAgrupadas.forEach((materia) => {
            const gruposVisibles = materia.grupos.filter(
                (grupo) =>
                    matchesSearch(materia, grupo, normalizedQuery) &&
                    matchesAvailabilityFilter(materia, grupo, state.availabilityFilter)
            );
            if (gruposVisibles.length > 0) {
                materiasFiltradas.push({ materia, grupos: gruposVisibles });
            }
        });

        const metrics = computeCounters(state.materiasAgrupadas, materiasFiltradas);
        updateFilterAndCounterUI(metrics);

        if (state.materiasAgrupadas.length === 0) {
            container.innerHTML = `
                <div class="storefront-state-card">
                    <i class="fa-regular fa-folder-open" aria-hidden="true"></i>
                    <h3>Sin oferta académica disponible</h3>
                    <p>Actualmente no hay clases publicadas para el periodo escolar activo.</p>
                </div>
            `;
            return;
        }

        if (materiasFiltradas.length === 0) {
            container.innerHTML = `
                <div class="storefront-state-card">
                    <i class="fa-solid fa-magnifying-glass" aria-hidden="true"></i>
                    <h3>No se encontraron coincidencias</h3>
                    <p>Ajusta tu búsqueda o cambia el filtro de disponibilidad para ver otros grupos.</p>
                </div>
            `;
            return;
        }

        const expandAll = normalizedQuery !== '' || materiasFiltradas.length <= 2;
        container.innerHTML = materiasFiltradas
            .map((item, index) => renderMateriaCard(item.materia, item.grupos, expandAll || index === 0))
            .join('');
    }

    /**
     * Actualiza la tarjeta de créditos y resumen inferior con las inscripciones activas del alumno.
     *
     * @param {Array<object>} inscripciones lista de InscripcionAlumnoDTO
     */
    function renderEnrolledSummary(inscripciones) {
        state.enrolledClaseIds = new Set();
        let totalCreditos = 0;

        if (Array.isArray(inscripciones)) {
            inscripciones.forEach((ins) => {
                if (ins && ins.clase) {
                    state.enrolledClaseIds.add(ins.clase.id);
                    totalCreditos += Number.isFinite(ins.clase.creditos) ? ins.clase.creditos : 0;
                }
            });
        }

        const cantidad = state.enrolledClaseIds.size;
        const porcentaje = Math.min(100, Math.round((totalCreditos / MAX_CREDITOS_PERIODO) * 100));

        const creditosEl = document.getElementById('creditos-actuales');
        const barraEl = document.getElementById('creditos-barra');
        const pillEl = document.getElementById('creditos-resumen-pill');
        const estadoEl = document.getElementById('creditos-estado-texto');
        const resumenAsignaturasEl = document.getElementById('resumen-inscritas');
        const resumenCreditosEl = document.getElementById('resumen-creditos');

        if (creditosEl) {
            creditosEl.textContent = String(totalCreditos);
        }
        if (barraEl) {
            barraEl.style.width = `${porcentaje}%`;
        }
        if (pillEl) {
            pillEl.innerHTML = `<i class="fa-solid fa-gauge" aria-hidden="true"></i><span>${cantidad} ${cantidad === 1 ? 'materia activa' : 'materias activas'}</span>`;
        }
        if (estadoEl) {
            estadoEl.textContent = totalCreditos >= 12 ? 'Carga en rango permitido' : 'Puedes agregar materias a tu carga';
        }
        if (resumenAsignaturasEl) {
            resumenAsignaturasEl.textContent = `${cantidad} ${cantidad === 1 ? 'asignatura inscrita' : 'asignaturas inscritas'}`;
        }
        if (resumenCreditosEl) {
            resumenCreditosEl.textContent = `• ${totalCreditos} créditos`;
        }
    }

    /**
     * Actualiza los datos de cabecera con el periodo activo y perfil del alumno autenticado.
     *
     * @param {object|null} periodo objeto PeriodoActivoDTO
     * @param {object|null} perfil objeto AlumnoPerfilDTO
     */
    function renderHeaderMetadata(periodo, perfil) {
        if (periodo && periodo.nombrePeriodo) {
            const pill = document.getElementById('carga-periodo-pill');
            const titulo = document.getElementById('carga-titulo');
            if (pill) {
                pill.innerHTML = `<i class="fa-regular fa-calendar" aria-hidden="true"></i><span>Periodo Académico ${escapeHtml(periodo.nombrePeriodo)}</span>`;
            }
            if (titulo) {
                titulo.textContent = `Carga Académica ${periodo.nombrePeriodo}`;
            }
        }

        if (perfil) {
            const nombreCompleto = [perfil.nombre, perfil.apellidoPaterno].filter(Boolean).join(' ').trim();
            if (nombreCompleto) {
                document.querySelectorAll('[data-user-name]').forEach((el) => {
                    el.textContent = nombreCompleto;
                });
            }
            const matriculaEl = document.getElementById('header-matricula');
            if (matriculaEl && perfil.matricula) {
                matriculaEl.textContent = `Matrícula ${perfil.matricula}`;
            }
        }
    }

    /**
     * Carga el catálogo desde GET /api/clases junto con el contexto del periodo e inscripciones activas.
     */
    async function loadCatalogData() {
        const alertContainer = document.getElementById('api-alert-container');

        try {
            const [clases, periodo, perfil, inscripciones] = await Promise.all([
                global.NexusApi.get('/api/clases', { alertContainer }),
                global.NexusApi.get('/api/periodos/activo', { silentError: true }).catch(() => null),
                global.NexusApi.get('/api/alumnos/me', { silentError: true }).catch(() => null),
                global.NexusApi.get('/api/alumnos/me/inscripciones', { silentError: true }).catch(() => [])
            ]);

            state.clases = Array.isArray(clases) ? clases : [];
            state.materiasAgrupadas = groupClassesByMateria(state.clases);
            renderEnrolledSummary(inscripciones);
            renderHeaderMetadata(periodo, perfil);
            renderCatalog();
        } catch (err) {
            const container = document.getElementById('catalogo-materias');
            if (container) {
                container.innerHTML = `
                    <div class="storefront-state-card">
                        <i class="fa-solid fa-triangle-exclamation" aria-hidden="true"></i>
                        <h3>No fue posible cargar la oferta académica</h3>
                        <p>${escapeHtml((err && err.message) || 'Ocurrió un error al consultar la API.')}</p>
                    </div>
                `;
            }
            updateFilterAndCounterUI(computeCounters([], []));
        }
    }

    /**
     * Conecta los eventos de búsqueda en tiempo real y filtros de disponibilidad.
     */
    function bindControls() {
        const searchInput = document.getElementById('buscador-catalogo');
        const clearBtn = document.getElementById('btn-limpiar-busqueda');
        const filterRadios = document.querySelectorAll('input[name="filtro-disponibilidad"]');

        if (searchInput) {
            searchInput.addEventListener('input', () => {
                state.searchQuery = searchInput.value;
                if (clearBtn) {
                    clearBtn.hidden = searchInput.value.trim() === '';
                }
                renderCatalog();
            });
        }

        if (clearBtn && searchInput) {
            clearBtn.addEventListener('click', () => {
                searchInput.value = '';
                state.searchQuery = '';
                clearBtn.hidden = true;
                searchInput.focus();
                renderCatalog();
            });
        }

        filterRadios.forEach((radio) => {
            radio.addEventListener('change', () => {
                if (radio.checked) {
                    state.availabilityFilter = radio.value;
                    renderCatalog();
                }
            });
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        bindControls();
        loadCatalogData();
    });

    global.NexusCarga = Object.freeze({
        groupClassesByMateria,
        renderCatalog,
        loadCatalogData
    });
})(window);
