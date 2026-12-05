/**
 * Lógica completa de Carga Académica:
 * -Oferta agrupada desde GET /api/clases, búsqueda y filtro de disponibilidad
 * -Seriación visual explícita y bloqueo de materias sin prerrequisitos aprobados
 * -Validación inmediata de empalmes horarios en cliente (hayEmpalme) y manejo de 409
 * -Alta (POST /api/alumnos/me/inscripciones) y baja con confirmación (DELETE) sin recargar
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
        inscripcionesActivas: [],
        enrolledByClaseId: new Map(),
        selectedClaseIds: new Set(),
        searchQuery: '',
        availabilityFilter: 'todas',
        isSubmitting: false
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

    const escapeHtml = (value) => global.NexusApi.escapeHtml(value);
    const toMinutes = (timeValue) => global.NexusApi.toMinutes(timeValue);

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
     * Determina si existe traslape horario entre dos bloques individuales o entre dos clases.
     * Evalúa coincidencia de día e intervalos semiabiertos [horaEntrada, horaSalida),
     * permitiendo bloques contiguos (ej. 10:00-12:00 y 12:00-14:00).
     *
     * @param {object} a bloque horario ({dia, horaEntrada, horaSalida}) o ClaseCatalogoDTO ({horarios})
     * @param {object} b bloque horario ({dia, horaEntrada, horaSalida}) o ClaseCatalogoDTO ({horarios})
     * @returns {boolean} {@code true} si existe al menos un traslape de horario
     */
    function hayEmpalme(a, b) {
        if (!a || !b) {
            return false;
        }

        if (Array.isArray(a.horarios) || Array.isArray(b.horarios)) {
            const horariosA = Array.isArray(a.horarios) ? a.horarios : [a];
            const horariosB = Array.isArray(b.horarios) ? b.horarios : [b];
            return horariosA.some((bloqueA) =>
                horariosB.some((bloqueB) => hayEmpalme(bloqueA, bloqueB))
            );
        }

        if (!a.dia || !b.dia || a.dia !== b.dia) {
            return false;
        }

        const startA = toMinutes(a.horaEntrada);
        const endA = toMinutes(a.horaSalida);
        const startB = toMinutes(b.horaEntrada);
        const endB = toMinutes(b.horaSalida);
        if (startA === null || endA === null || startB === null || endB === null) {
            return false;
        }
        if (startA >= endA || startB >= endB) {
            return false;
        }

        return startA < endB && startB < endA;
    }

    /**
     * Encuentra el primer bloque en conflicto entre dos clases para construir mensajes descriptivos.
     *
     * @param {object} claseA primera clase
     * @param {object} claseB segunda clase
     * @returns {string|null} texto del bloque traslapado o null si no hay empalme
     */
    function findOverlappingBlockLabel(claseA, claseB) {
        if (!claseA || !claseB || !Array.isArray(claseA.horarios) || !Array.isArray(claseB.horarios)) {
            return null;
        }
        for (const bloqueA of claseA.horarios) {
            for (const bloqueB of claseB.horarios) {
                if (hayEmpalme(bloqueA, bloqueB)) {
                    const diaLabel = DIAS_CORTOS[bloqueB.dia] || bloqueB.dia;
                    return `${diaLabel} ${formatTime(bloqueB.horaEntrada)}–${formatTime(bloqueB.horaSalida)}`;
                }
            }
        }
        return null;
    }

    /**
     * Construye el nombre legible de una clase combinando materia y grupo.
     *
     * @param {object} clase objeto ClaseCatalogoDTO
     * @returns {string} etiqueta legible de la clase
     */
    function formatClaseName(clase) {
        if (!clase) {
            return 'Clase';
        }
        const materia = clase.materiaNombre || '';
        const grupo = clase.nombre || '';
        if (materia && grupo && normalizeText(materia) !== normalizeText(grupo)) {
            return `${materia} (${grupo})`;
        }
        return materia || grupo || clase.clave || `Clase ${clase.id}`;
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
     * Evalúa empalmes horarios entre la selección actual, las inscripciones activas
     * y entre las propias clases seleccionadas.
     *
     * @returns {{conflictsByClaseId: Map<number, string>, messages: string[]}} mapa de conflictos por clase y mensajes únicos
     */
    function detectSelectionConflicts() {
        const conflictsByClaseId = new Map();
        const messages = [];
        const seenPairs = new Set();

        const selectedClasses = state.clases.filter((c) => state.selectedClaseIds.has(c.id));
        const activeClasses = state.inscripcionesActivas
            .map((ins) => ins && ins.clase)
            .filter(Boolean);

        // 1. Comparar selección actual contra inscripciones activas
        selectedClasses.forEach((sel) => {
            activeClasses.forEach((act) => {
                if (sel.id === act.id) {
                    return;
                }
                const block = findOverlappingBlockLabel(sel, act);
                if (block) {
                    const msg = `${formatClaseName(sel)} se empalma con tu clase inscrita ${formatClaseName(act)} (${block}).`;
                    conflictsByClaseId.set(sel.id, `Choca con: ${formatClaseName(act)} (${block})`);
                    const pairKey = `act:${sel.id}-${act.id}`;
                    if (!seenPairs.has(pairKey)) {
                        seenPairs.add(pairKey);
                        messages.push(msg);
                    }
                }
            });
        });

        // 2. Comparar selección actual entre sí
        for (let i = 0; i < selectedClasses.length; i += 1) {
            for (let j = i + 1; j < selectedClasses.length; j += 1) {
                const a = selectedClasses[i];
                const b = selectedClasses[j];
                const block = findOverlappingBlockLabel(a, b);
                if (block) {
                    const msg = `${formatClaseName(a)} se empalma con ${formatClaseName(b)} (${block}).`;
                    if (!conflictsByClaseId.has(a.id)) {
                        conflictsByClaseId.set(a.id, `Choca con: ${formatClaseName(b)} (${block})`);
                    }
                    if (!conflictsByClaseId.has(b.id)) {
                        conflictsByClaseId.set(b.id, `Choca con: ${formatClaseName(a)} (${block})`);
                    }
                    const pairKey = `sel:${Math.min(a.id, b.id)}-${Math.max(a.id, b.id)}`;
                    if (!seenPairs.has(pairKey)) {
                        seenPairs.add(pairKey);
                        messages.push(msg);
                    }
                }
            }
        }

        // 3. Advertencia preventiva en grupos no seleccionados que choquen con carga/selección actual
        const comparisonPool = [...activeClasses, ...selectedClasses];
        state.clases.forEach((candidate) => {
            if (state.selectedClaseIds.has(candidate.id) || state.enrolledByClaseId.has(candidate.id)) {
                return;
            }
            for (const existing of comparisonPool) {
                if (candidate.id === existing.id) {
                    continue;
                }
                const block = findOverlappingBlockLabel(candidate, existing);
                if (block) {
                    conflictsByClaseId.set(candidate.id, `Choca con: ${formatClaseName(existing)} (${block})`);
                    break;
                }
            }
        });

        return { conflictsByClaseId, messages };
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
     * Renderiza la lista explícita de prerrequisitos de una materia como chips informativos.
     *
     * @param {Array<object>} prerrequisitos lista de PrerrequisitoDTO
     * @returns {string} HTML de los chips de prerrequisitos o cadena vacía si no aplica
     */
    function renderPrerequisiteChips(prerrequisitos) {
        if (!Array.isArray(prerrequisitos) || prerrequisitos.length === 0) {
            return '';
        }
        const chipsHtml = prerrequisitos.map((prereq) => {
            const label = prereq.clave
                ? `${prereq.clave} ${prereq.nombre || ''}`.trim()
                : (prereq.nombre || 'Prerrequisito');
            const chipClass = prereq.aprobado ? 'prereq-chip--ok' : 'prereq-chip--missing';
            const iconClass = prereq.aprobado ? 'fa-check' : 'fa-lock';
            const statusText = prereq.aprobado ? 'Aprobada' : 'Pendiente';
            return `<span class="prereq-chip ${chipClass}"><i class="fa-solid ${iconClass}" aria-hidden="true"></i> ${escapeHtml(label)} (${statusText})</span>`;
        }).join('');

        return `<div class="prereq-chips" aria-label="Prerrequisitos de la materia">${chipsHtml}</div>`;
    }

    /**
     * Renderiza el HTML de una tarjeta de grupo con su estado, empalmes y acciones disponibles.
     *
     * @param {object} materia materia padre
     * @param {object} grupo objeto ClaseCatalogoDTO
     * @param {Map<number, string>} conflictsByClaseId mapa de mensajes de empalme por claseId
     * @returns {string} HTML de la tarjeta del grupo
     */
    function renderGroupCard(materia, grupo, conflictsByClaseId) {
        const cupoMaximo = Math.max(grupo.cupoMaximo || 0, 0);
        const cupoDisponible = Math.max(grupo.cupoDisponible || 0, 0);
        const ocupados = Math.max(cupoMaximo - cupoDisponible, 0);
        const porcentaje = cupoMaximo > 0 ? Math.min(100, Math.round((ocupados / cupoMaximo) * 100)) : 100;

        const inscripcion = state.enrolledByClaseId.get(grupo.id) || null;
        const estaInscrito = Boolean(inscripcion);
        const estaSeleccionado = state.selectedClaseIds.has(grupo.id);
        const bloqueadaPorSeriacion = materia.estadoSeriacion === 'BLOQUEADA';
        const sinCupo = cupoDisponible <= 0;
        const empalmeMensaje = conflictsByClaseId.get(grupo.id) || '';
        const disabled = bloqueadaPorSeriacion || sinCupo || estaInscrito;

        const faltantes = materia.prerrequisitos
            .filter((p) => p && !p.aprobado)
            .map((p) => p.nombre || p.clave)
            .filter(Boolean);
        const motivoBloqueo = faltantes.length > 0
            ? `Bloqueada (falta: ${faltantes.join(', ')})`
            : 'Bloqueada por seriación';

        const { horarioTexto, aulaTexto } = formatHorarios(grupo.horarios);
        const docenteTexto = grupo.docente && grupo.docente.trim() !== ''
            ? grupo.docente
            : 'Docente por asignar';

        let statusPillHtml = '<span class="status-pill-gray">Disponible</span>';
        if (estaInscrito) {
            statusPillHtml = '<span class="status-pill-blue">Inscrito</span>';
        } else if (bloqueadaPorSeriacion) {
            statusPillHtml = '<span class="badge-status-locked">Bloqueada</span>';
        } else if (empalmeMensaje) {
            statusPillHtml = '<span class="badge-empalme-warning"><i class="fa-solid fa-triangle-exclamation" aria-hidden="true"></i> Empalme</span>';
        } else if (estaSeleccionado) {
            statusPillHtml = '<span class="status-pill-blue">Seleccionada</span>';
        } else if (sinCupo) {
            statusPillHtml = '<span class="badge-status-locked">Sin cupo</span>';
        }

        const cardClasses = ['grupo-card'];
        if (estaInscrito || estaSeleccionado) {
            cardClasses.push('grupo-selected');
        }
        if (empalmeMensaje && !estaInscrito) {
            cardClasses.push('grupo-empalme');
        }
        if (disabled && !estaInscrito) {
            cardClasses.push('grupo-card--disabled');
        }

        const radioId = `grupo-${grupo.id}`;
        const radioName = `materia_${escapeHtml(materia.clave)}`;

        let footerActionHtml = '';
        if (estaInscrito && inscripcion) {
            footerActionHtml = `
                <div class="grupo-actions-row">
                    <span class="status-pill-blue">Inscripción activa</span>
                    <button type="button" class="btn-baja-clase" data-action="drop" data-inscripcion-id="${escapeHtml(inscripcion.id)}">
                        <i class="fa-solid fa-trash-can" aria-hidden="true"></i> Dar de baja
                    </button>
                </div>
            `;
        } else if (bloqueadaPorSeriacion) {
            footerActionHtml = `
                <div class="grupo-actions-row">
                    <button type="button" class="btn-inscribir-bloqueado" disabled aria-disabled="true">
                        <i class="fa-solid fa-lock" aria-hidden="true"></i> ${escapeHtml(motivoBloqueo)}
                    </button>
                </div>
            `;
        } else if (estaSeleccionado) {
            footerActionHtml = `
                <div class="grupo-actions-row">
                    <span class="status-pill-blue">Lista para inscribir</span>
                    <button type="button" class="btn-quitar-seleccion" data-action="deselect" data-clase-id="${escapeHtml(grupo.id)}">
                        <i class="fa-solid fa-xmark" aria-hidden="true"></i> Quitar
                    </button>
                </div>
            `;
        }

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
                            data-materia-key="${escapeHtml(materia.clave)}"
                            ${estaInscrito || estaSeleccionado ? 'checked' : ''}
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

                ${empalmeMensaje ? `<p class="empalme-msg"><i class="fa-solid fa-triangle-exclamation" aria-hidden="true"></i> ${escapeHtml(empalmeMensaje)}</p>` : ''}

                <div class="cupos-box">
                    <div class="cupos-labels">
                        <span>Capacidad: <strong>${ocupados} / ${cupoMaximo} cupos</strong></span>
                        <strong>${cupoDisponible} ${cupoDisponible === 1 ? 'libre' : 'libres'}</strong>
                    </div>
                    <div class="cupos-bar">
                        <div class="cupos-fill" style="width: ${porcentaje}%;"></div>
                    </div>
                </div>

                ${footerActionHtml}
            </article>
        `;
    }

    /**
     * Renderiza el acordeón de una materia con sus prerrequisitos explícitos, estado de seriación y grupos.
     *
     * @param {object} materia materia agrupada
     * @param {Array<object>} gruposVisibles grupos visibles para el filtro actual
     * @param {boolean} isOpen determina si el bloque inicia expandido
     * @param {Map<number, string>} conflictsByClaseId mapa de empalmes por claseId
     * @returns {string} HTML del bloque {@code <details class="materia-item">}
     */
    function renderMateriaCard(materia, gruposVisibles, isOpen, conflictsByClaseId) {
        const esBloqueada = materia.estadoSeriacion === 'BLOQUEADA';
        const esCumplida = materia.estadoSeriacion === 'CUMPLIDA';
        const tieneInscrita = gruposVisibles.some((g) => state.enrolledByClaseId.has(g.id));
        const tieneSeleccionada = gruposVisibles.some((g) => state.selectedClaseIds.has(g.id));
        const gruposConCupo = gruposVisibles.filter((g) => (g.cupoDisponible || 0) > 0).length;

        const faltantes = materia.prerrequisitos.filter((p) => p && !p.aprobado);
        const faltantesTexto = faltantes
            .map((p) => (p.clave ? `${p.clave} ${p.nombre || ''}`.trim() : (p.nombre || '')))
            .filter(Boolean)
            .join(', ');

        let estadoBadgeHtml = '';
        if (tieneInscrita) {
            estadoBadgeHtml = '<span class="badge-status-selected"><i class="fa-regular fa-circle-check" aria-hidden="true"></i> Inscrita</span>';
        } else if (tieneSeleccionada) {
            estadoBadgeHtml = '<span class="badge-status-selected"><i class="fa-regular fa-circle-check" aria-hidden="true"></i> 1 Seleccionado</span>';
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
                        <p>No puedes inscribir ni seleccionar esta materia hasta aprobar: <strong>${escapeHtml(faltantesTexto)}</strong>.</p>
                        <ul class="prereq-list">${listaPrereqsHtml}</ul>
                    </div>
                </div>
            `;
        }

        const prereqChipsHtml = renderPrerequisiteChips(materia.prerrequisitos);
        const groupsHtml = gruposVisibles
            .map((grupo) => renderGroupCard(materia, grupo, conflictsByClaseId))
            .join('');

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
                        ${prereqChipsHtml}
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
     * Actualiza la visibilidad del banner de empalme inmediato y el estado del botón confirmar.
     *
     * @param {{messages: string[]}} conflictReport reporte devuelto por {@link detectSelectionConflicts}
     */
    function updateConflictBannerAndConfirmBar(conflictReport) {
        const banner = document.getElementById('empalme-alert-banner');
        const bannerMsg = document.getElementById('empalme-alert-mensaje');
        const confirmBtn = document.getElementById('btn-confirmar-carga');
        const confirmNote = document.getElementById('confirm-note');

        const hasConflict = conflictReport.messages.length > 0;
        if (banner && bannerMsg) {
            if (hasConflict) {
                bannerMsg.textContent = conflictReport.messages.join(' ');
                banner.hidden = false;
            } else {
                bannerMsg.textContent = '';
                banner.hidden = true;
            }
        }

        const selectedCount = state.selectedClaseIds.size;
        const enrolledCount = state.enrolledByClaseId.size;
        const enrolledCredits = state.inscripcionesActivas.reduce(
            (sum, ins) => sum + (ins && ins.clase && Number.isFinite(ins.clase.creditos) ? ins.clase.creditos : 0),
            0
        );
        const selectedCredits = state.clases
            .filter((c) => state.selectedClaseIds.has(c.id))
            .reduce((sum, c) => sum + (Number.isFinite(c.creditos) ? c.creditos : 0), 0);
        const totalCredits = enrolledCredits + selectedCredits;

        const resumenInscritas = document.getElementById('resumen-inscritas');
        const resumenSeleccionadas = document.getElementById('resumen-seleccionadas');
        const resumenCreditos = document.getElementById('resumen-creditos');

        if (resumenInscritas) {
            resumenInscritas.textContent = `${enrolledCount} ${enrolledCount === 1 ? 'inscrita' : 'inscritas'}`;
        }
        if (resumenSeleccionadas) {
            resumenSeleccionadas.textContent = `• ${selectedCount} por inscribir`;
        }
        if (resumenCreditos) {
            resumenCreditos.textContent = `• ${totalCredits} créditos`;
        }

        if (confirmBtn) {
            confirmBtn.disabled = state.isSubmitting || selectedCount === 0 || hasConflict;
        }
        if (confirmNote) {
            if (hasConflict) {
                confirmNote.textContent = 'Resuelve el empalme de horario antes de confirmar tu carga.';
            } else if (selectedCount > 0) {
                confirmNote.textContent = `Listo para inscribir ${selectedCount} ${selectedCount === 1 ? 'clase' : 'clases'} (${selectedCredits} créditos nuevos).`;
            } else {
                confirmNote.textContent = 'Selecciona al menos un grupo disponible para inscribir.';
            }
        }
    }

    /**
     * Renderiza la lista de materias inscritas con botones reales de baja y actualiza la vista rápida de horario.
     */
    function renderEnrolledListAndSchedulePreview() {
        const listEl = document.getElementById('mis-inscripciones-lista');
        const countEl = document.getElementById('mis-inscripciones-count');
        const previewEl = document.getElementById('horario-carga-preview');

        const activas = state.inscripcionesActivas;
        if (countEl) {
            countEl.textContent = `${activas.length} ${activas.length === 1 ? 'activa' : 'activas'}`;
        }

        if (listEl) {
            if (activas.length === 0) {
                listEl.innerHTML = `
                    <div class="storefront-state-card">
                        <i class="fa-regular fa-rectangle-list" aria-hidden="true"></i>
                        <h3>Aún no tienes materias inscritas</h3>
                        <p>Selecciona grupos disponibles del catálogo y confirma tu carga académica.</p>
                    </div>
                `;
            } else {
                listEl.innerHTML = activas.map((ins) => {
                    const clase = ins.clase || {};
                    const { horarioTexto, aulaTexto } = formatHorarios(clase.horarios);
                    const titulo = formatClaseName(clase);
                    return `
                        <article class="inscripcion-activa-card" data-inscripcion-id="${escapeHtml(ins.id)}">
                            <div class="inscripcion-activa-info">
                                <span class="code-tag">${escapeHtml(clase.materiaClave || clase.clave || '')}</span>
                                <h4>${escapeHtml(titulo)}</h4>
                                <p>NRC ${escapeHtml(clase.clave || '-')} • ${escapeHtml(horarioTexto)} • ${escapeHtml(aulaTexto)} • ${escapeHtml(clase.creditos || 0)} créd.</p>
                            </div>
                            <button type="button" class="btn-baja-clase" data-action="drop" data-inscripcion-id="${escapeHtml(ins.id)}">
                                <i class="fa-solid fa-trash-can" aria-hidden="true"></i> Dar de baja
                            </button>
                        </article>
                    `;
                }).join('');
            }
        }

        if (previewEl) {
            if (global.NexusHorario && typeof global.NexusHorario.renderWeeklyGrid === 'function') {
                global.NexusHorario.renderWeeklyGrid(previewEl, activas, { interactive: false });
            } else if (activas.length === 0) {
                previewEl.innerHTML = '<p class="user-id">Sin clases inscritas para mostrar en horario.</p>';
            }
        }
    }

    /**
     * Filtra y renderiza el catálogo completo en el DOM junto con conflictos, resumen y horario.
     */
    function renderCatalog() {
        const container = document.getElementById('catalogo-materias');
        const conflictReport = detectSelectionConflicts();
        updateConflictBannerAndConfirmBar(conflictReport);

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

        const expandAll = normalizedQuery !== '' || materiasFiltradas.length <= 3;
        container.innerHTML = materiasFiltradas
            .map((item, index) =>
                renderMateriaCard(
                    item.materia,
                    item.grupos,
                    expandAll || index === 0 || item.grupos.some((g) => state.selectedClaseIds.has(g.id)),
                    conflictReport.conflictsByClaseId
                )
            )
            .join('');
    }

    /**
     * Actualiza la tarjeta de créditos y el mapa de inscripciones activas del alumno.
     *
     * @param {Array<object>} inscripciones lista de InscripcionAlumnoDTO
     */
    function renderEnrolledSummary(inscripciones) {
        state.inscripcionesActivas = Array.isArray(inscripciones) ? inscripciones : [];
        state.enrolledByClaseId = new Map();
        let totalCreditos = 0;

        state.inscripcionesActivas.forEach((ins) => {
            if (ins && ins.clase) {
                state.enrolledByClaseId.set(ins.clase.id, ins);
                state.selectedClaseIds.delete(ins.clase.id);
                totalCreditos += Number.isFinite(ins.clase.creditos) ? ins.clase.creditos : 0;
            }
        });

        const cantidad = state.enrolledByClaseId.size;
        const porcentaje = Math.min(100, Math.round((totalCreditos / MAX_CREDITOS_PERIODO) * 100));

        const creditosEl = document.getElementById('creditos-actuales');
        const barraEl = document.getElementById('creditos-barra');
        const pillEl = document.getElementById('creditos-resumen-pill');
        const estadoEl = document.getElementById('creditos-estado-texto');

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

        renderEnrolledListAndSchedulePreview();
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
     * Selecciona un grupo del catálogo validando que la materia no esté bloqueada por seriación.
     * Mantiene como máximo un grupo seleccionado por materia y dispara la validación de empalmes.
     *
     * @param {number} claseId identificador de la clase seleccionada
     */
    function selectGrupo(claseId) {
        const clase = state.clases.find((c) => c.id === claseId);
        if (!clase || clase.estadoSeriacion === 'BLOQUEADA' || (clase.cupoDisponible || 0) <= 0) {
            return;
        }
        if (state.enrolledByClaseId.has(claseId)) {
            return;
        }

        const materia = state.materiasAgrupadas.find((m) => m.grupos.some((g) => g.id === claseId));
        if (materia) {
            materia.grupos.forEach((g) => {
                if (g.id !== claseId) {
                    state.selectedClaseIds.delete(g.id);
                }
            });
        }

        state.selectedClaseIds.add(claseId);
        renderCatalog();
    }

    /**
     * Quita una clase de la preselección actual del alumno.
     *
     * @param {number} claseId identificador de la clase a deseleccionar
     */
    function deselectGrupo(claseId) {
        state.selectedClaseIds.delete(claseId);
        renderCatalog();
    }

    /**
     * Recarga el catálogo y las inscripciones activas desde la API sin recargar la página.
     */
    async function refreshCatalogAndEnrollments() {
        const alertContainer = document.getElementById('api-alert-container');
        const [clases, inscripciones] = await Promise.all([
            global.NexusApi.get('/api/clases', { alertContainer }),
            global.NexusApi.get('/api/alumnos/me/inscripciones', { alertContainer })
        ]);

        state.clases = Array.isArray(clases) ? clases : [];
        state.materiasAgrupadas = groupClassesByMateria(state.clases);
        renderEnrolledSummary(inscripciones);
        renderCatalog();
    }

    /**
     * Envía las clases seleccionadas a POST /api/alumnos/me/inscripciones,
     * manejando conflictos 409 del servidor y actualizando UI, cupos y horario sin recargar.
     */
    async function inscribirSeleccionadas() {
        if (state.isSubmitting || state.selectedClaseIds.size === 0) {
            return;
        }

        const conflictReport = detectSelectionConflicts();
        if (conflictReport.messages.length > 0) {
            updateConflictBannerAndConfirmBar(conflictReport);
            return;
        }

        const alertContainer = document.getElementById('api-alert-container');
        const claseIDs = Array.from(state.selectedClaseIds);

        state.isSubmitting = true;
        updateConflictBannerAndConfirmBar(conflictReport);

        try {
            const inscripcionesActualizadas = await global.NexusApi.post(
                '/api/alumnos/me/inscripciones',
                { claseIDs },
                { alertContainer }
            );
            state.selectedClaseIds.clear();

            const clases = await global.NexusApi.get('/api/clases', { alertContainer });
            state.clases = Array.isArray(clases) ? clases : [];
            state.materiasAgrupadas = groupClassesByMateria(state.clases);
            renderEnrolledSummary(inscripcionesActualizadas);
            renderCatalog();

            global.NexusApi.showAlert(
                'Inscripción registrada correctamente en tu carga académica.',
                'success',
                alertContainer
            );
        } catch (err) {
            if (err && (err.status === 409 || err.status === 422)) {
                try {
                    await refreshCatalogAndEnrollments();
                } catch (_) {
                    // La alerta principal ya fue mostrada por NexusApi
                }
            }
        } finally {
            state.isSubmitting = false;
            updateConflictBannerAndConfirmBar(detectSelectionConflicts());
        }
    }

    /**
     * Solicita confirmación al usuario y da de baja una inscripción real vía
     * DELETE /api/alumnos/me/inscripciones/{inscripcionId}, actualizando UI sin recargar.
     *
     * @param {number} inscripcionId identificador dinámico de la inscripción a dar de baja
     */
    async function darDeBajaInscripcion(inscripcionId) {
        if (!Number.isFinite(inscripcionId) || state.isSubmitting) {
            return;
        }

        const inscripcion = state.inscripcionesActivas.find((ins) => ins && ins.id === inscripcionId);
        const nombreClase = inscripcion && inscripcion.clase ? formatClaseName(inscripcion.clase) : 'esta materia';
        const confirmar = global.confirm(`¿Deseas dar de baja ${nombreClase} de tu carga académica?`);
        if (!confirmar) {
            return;
        }

        const alertContainer = document.getElementById('api-alert-container');
        state.isSubmitting = true;
        updateConflictBannerAndConfirmBar(detectSelectionConflicts());

        try {
            await global.NexusApi.del(`/api/alumnos/me/inscripciones/${inscripcionId}`, { alertContainer });
            await refreshCatalogAndEnrollments();
            global.NexusApi.showAlert(
                `Se dio de baja ${nombreClase} y se actualizó tu horario.`,
                'success',
                alertContainer
            );
        } finally {
            state.isSubmitting = false;
            updateConflictBannerAndConfirmBar(detectSelectionConflicts());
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
            updateConflictBannerAndConfirmBar({ messages: [] });
        }
    }

    /**
     * Conecta los eventos de búsqueda, filtros, selección de grupos, alta y baja.
     */
    function bindControls() {
        const searchInput = document.getElementById('buscador-catalogo');
        const clearBtn = document.getElementById('btn-limpiar-busqueda');
        const filterRadios = document.querySelectorAll('input[name="filtro-disponibilidad"]');
        const confirmBtn = document.getElementById('btn-confirmar-carga');
        const catalogContainer = document.getElementById('catalogo-materias');
        const enrolledContainer = document.getElementById('mis-inscripciones-lista');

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

        if (catalogContainer) {
            catalogContainer.addEventListener('change', (event) => {
                const target = event.target;
                if (target && target.classList && target.classList.contains('grupo-radio')) {
                    const claseId = Number(target.value);
                    if (Number.isFinite(claseId)) {
                        selectGrupo(claseId);
                    }
                }
            });

            catalogContainer.addEventListener('click', (event) => {
                const actionBtn = event.target && event.target.closest ? event.target.closest('[data-action]') : null;
                if (!actionBtn) {
                    return;
                }
                const action = actionBtn.getAttribute('data-action');
                if (action === 'deselect') {
                    const claseId = Number(actionBtn.getAttribute('data-clase-id'));
                    deselectGrupo(claseId);
                } else if (action === 'drop') {
                    const inscripcionId = Number(actionBtn.getAttribute('data-inscripcion-id'));
                    darDeBajaInscripcion(inscripcionId);
                }
            });
        }

        if (enrolledContainer) {
            enrolledContainer.addEventListener('click', (event) => {
                const dropBtn = event.target && event.target.closest
                    ? event.target.closest('[data-action="drop"]')
                    : null;
                if (!dropBtn) {
                    return;
                }
                const inscripcionId = Number(dropBtn.getAttribute('data-inscripcion-id'));
                darDeBajaInscripcion(inscripcionId);
            });
        }

        if (confirmBtn) {
            confirmBtn.addEventListener('click', () => {
                inscribirSeleccionadas();
            });
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        bindControls();
        loadCatalogData();
    });

    global.NexusCarga = Object.freeze({
        groupClassesByMateria,
        hayEmpalme,
        detectSelectionConflicts,
        selectGrupo,
        deselectGrupo,
        inscribirSeleccionadas,
        darDeBajaInscripcion,
        renderCatalog,
        loadCatalogData
    });
})(window);
