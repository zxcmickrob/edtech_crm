const calState = {
    weekStart: getMonday(new Date()),
    selectedTutorId: '',
    mobileDayIso: null
};

const START_HOUR = 8;
const END_HOUR = 22;
const HOUR_HEIGHT = 86;

const STATUS_LABELS = {
    PLANNED: 'План',
    PAID: 'Оплачено',
    CANCELLED: 'Отменено',
    COMPLETED: 'Проведено'
};

function timeToMinutes(t) {
    const [h, m] = String(t).split(':').map(Number);
    return h * 60 + m;
}

function shortTime(t) {
    return String(t).slice(0, 5);
}

// Цвет и подпись для карточки занятия
function getLessonBadge(lesson) {
    const isTrial = lesson.lessonType === 'TRIAL';
    if (isTrial) {
        return {
            cls: 'badge-TRIAL',
            text: lesson.status === 'COMPLETED' ? 'Пробное ✓' : 'Пробное'
        };
    }
    if (lesson.status === 'COMPLETED' && lesson.paymentStatus === 'PENDING') {
        return { cls: 'badge-REVIEW', text: 'На проверке' };
    }
    if (lesson.status === 'COMPLETED' && lesson.paymentStatus === 'REJECTED') {
        return { cls: 'badge-REJECTED', text: 'Чек отклонён' };
    }
    return {
        cls: `badge-${lesson.status}`,
        text: STATUS_LABELS[lesson.status] || lesson.status
    };
}

async function renderCalendar() {
    const role = appState.user.role;
    document.getElementById('page-title').textContent = 'Расписание занятий';

    const actions = document.getElementById('topbar-actions');
    if (role === 'TUTOR' || role === 'DIRECTOR') {
        actions.innerHTML = `
            <button type="button" class="btn" id="btn-recurring">${ICONS.settings} Настроить постоянное расписание</button>
            <button type="button" class="btn" id="btn-free-slot">+ Свободное окно</button>
            <button type="button" class="btn btn-primary" id="btn-add-lesson">+ Добавить занятие</button>
        `;
        document.getElementById('btn-recurring').onclick = () => openRecurringModal();
        document.getElementById('btn-free-slot').onclick = () => openFreeSlotModal();
        document.getElementById('btn-add-lesson').onclick = () => openAddLessonModal();
    } else {
        actions.innerHTML = `<button type="button" class="btn btn-primary" id="btn-add-trial">+ Назначить пробное</button>`;
        document.getElementById('btn-add-trial').onclick = () => openAddLessonModal({ forceTrial: true });
    }

    const from = new Date(calState.weekStart);
    const to = new Date(calState.weekStart);
    to.setDate(to.getDate() + 6);

    const fromStr = toIsoDate(from);
    const toStr = toIsoDate(to);
    const tutorQuery = calState.selectedTutorId ? `&tutorId=${calState.selectedTutorId}` : '';

    const [lessons, slots] = await Promise.all([
        api.get(`/api/lessons?from=${fromStr}&to=${toStr}${tutorQuery}`),
        api.get(`/api/availability?from=${fromStr}&to=${toStr}${tutorQuery}`)
    ]);

    const weekLabel = `${from.getDate()}–${to.getDate()} ${MONTH_NAMES_GEN[to.getMonth()]} ${to.getFullYear()} г.`;
    const tutorFilterHtml = role !== 'TUTOR' ? `
        <select id="cal-tutor-filter" class="filter-select">
            <option value="">Все репетиторы</option>
            ${appState.tutors.map(t => `
                <option value="${t.id}" ${String(t.id) === String(calState.selectedTutorId) ? 'selected' : ''}>
                    ${escapeHtml(t.fullName)}${t.specialization ? ' (' + escapeHtml(t.specialization) + ')' : ''}
                </option>
            `).join('')}
        </select>
    ` : '';

    const todayStr = toIsoDate(new Date());
    const days = [];
    for (let i = 0; i < 7; i++) {
        const d = new Date(from);
        d.setDate(d.getDate() + i);
        days.push({ date: d, iso: toIsoDate(d), dow: i + 1 });
    }

    let hoursHtml = '';
    for (let h = START_HOUR; h < END_HOUR; h++) {
        hoursHtml += `<div class="cal-hour-label">${String(h).padStart(2, '0')}:00</div>`;
    }

    const content = document.getElementById('main-content');
    content.innerHTML = `
        <div class="calendar-toolbar">
            <div class="week-nav">
                <button type="button" class="btn btn-outline btn-icon" id="week-prev" title="Предыдущая неделя">◀</button>
                <span class="week-label">${weekLabel}</span>
                <button type="button" class="btn btn-outline btn-icon" id="week-next" title="Следующая неделя">▶</button>
                <button type="button" class="btn btn-outline btn-sm" id="week-today">Сегодня</button>
                ${tutorFilterHtml}
            </div>
            <div class="legend">
                <span><i class="legend-dot" style="background:var(--paid)"></i>Оплачено</span>
                <span><i class="legend-dot" style="background:var(--completed)"></i>Проведено</span>
                <span><i class="legend-dot" style="background:var(--planned)"></i>В планах</span>
                <span><i class="legend-dot" style="background:var(--cancelled)"></i>Отменено</span>
                <span><i class="legend-dot" style="background:var(--trial)"></i>Пробное</span>
            </div>
        </div>

        <div class="calendar-grid">
            <div class="cal-head">Время</div>
            ${days.map(d => `
                <div class="cal-head ${d.iso === todayStr ? 'today' : ''}">
                    ${DAY_NAMES[d.dow]}
                    <span class="day-num">${d.date.getDate()}</span>
                </div>
            `).join('')}

            <div class="cal-time-col">${hoursHtml}</div>
            ${days.map(d => `<div class="cal-day-col ${d.iso === todayStr ? 'today' : ''}" data-date="${d.iso}"></div>`).join('')}
        </div>

        <div id="mobile-schedule" class="mobile-schedule"></div>
    `;

    document.getElementById('week-prev').onclick = () => {
        calState.weekStart.setDate(calState.weekStart.getDate() - 7);
        calState.mobileDayIso = null;
        renderCalendar();
    };
    document.getElementById('week-next').onclick = () => {
        calState.weekStart.setDate(calState.weekStart.getDate() + 7);
        calState.mobileDayIso = null;
        renderCalendar();
    };
    document.getElementById('week-today').onclick = () => {
        calState.weekStart = getMonday(new Date());
        calState.mobileDayIso = toIsoDate(new Date());
        renderCalendar();
    };
    const filterEl = document.getElementById('cal-tutor-filter');
    if (filterEl) {
        filterEl.onchange = () => { calState.selectedTutorId = filterEl.value; renderCalendar(); };
    }

    const showTutorOnCard = role !== 'TUTOR' && !calState.selectedTutorId;
    const tutorNameById = {};
    (appState.tutors || []).forEach(t => { tutorNameById[t.id] = t.fullName; });

    // Объединяем занятия и свободные окна по дням для общей раскладки по дорожкам
    const eventsByDay = {};
    slots.forEach(slot => {
        if (!eventsByDay[slot.slotDate]) eventsByDay[slot.slotDate] = [];
        eventsByDay[slot.slotDate].push({
            kind: 'slot',
            data: slot,
            start: timeToMinutes(slot.startTime),
            end: timeToMinutes(slot.endTime)
        });
    });
    lessons.forEach(l => {
        if (!eventsByDay[l.lessonDate]) eventsByDay[l.lessonDate] = [];
        eventsByDay[l.lessonDate].push({
            kind: 'lesson',
            data: l,
            start: timeToMinutes(l.startTime),
            end: timeToMinutes(l.endTime)
        });
    });

    for (const dateKey in eventsByDay) {
        const dayEvents = eventsByDay[dateKey];
        const col = content.querySelector(`.cal-day-col[data-date="${dateKey}"]`);
        if (!col) continue;

        dayEvents.sort((a, b) => a.start - b.start || a.end - b.end);

        // Разбиваем пересекающиеся события на кластеры
        const clusters = [];
        let currentCluster = [];
        let clusterEnd = -1;
        dayEvents.forEach(ev => {
            if (currentCluster.length > 0 && ev.start >= clusterEnd) {
                clusters.push(currentCluster);
                currentCluster = [];
                clusterEnd = -1;
            }
            currentCluster.push(ev);
            if (ev.end > clusterEnd) clusterEnd = ev.end;
        });
        if (currentCluster.length > 0) clusters.push(currentCluster);

        clusters.forEach(cluster => {
            const placed = [];
            let maxLane = 0;
            cluster.forEach(ev => {
                let lane = 0;
                while (placed.some(p => p.lane === lane && p.start < ev.end && p.end > ev.start)) {
                    lane++;
                }
                if (lane > maxLane) maxLane = lane;
                placed.push({ ...ev, lane });
            });

            const totalLanes = maxLane + 1;
            const widthPct = 100 / totalLanes;

            placed.forEach(item => {
                const leftPct = item.lane * widthPct;
                const top = Math.max(0, (item.start - START_HOUR * 60) * HOUR_HEIGHT / 60);

                if (item.kind === 'slot') {
                    const slot = item.data;
                    const height = Math.max(46, (item.end - item.start) * HOUR_HEIGHT / 60);
                    const el = document.createElement('div');
                    el.className = 'free-slot';
                    el.style.top = `${top}px`;
                    el.style.height = `${height}px`;
                    el.style.left = `calc(${leftPct}% + 3px)`;
                    el.style.width = `calc(${widthPct}% - 6px)`;
                    const tLabel = showTutorOnCard && tutorNameById[slot.tutorId] ? ` (${tutorNameById[slot.tutorId]})` : '';
                    el.textContent = `+ Свободно${tLabel}`;
                    el.title = `${shortTime(slot.startTime)}–${shortTime(slot.endTime)}${tLabel}`;
                    el.onclick = () => {
                        if (role === 'MANAGER') {
                            openAddLessonModal({
                                forceTrial: true,
                                lessonDate: slot.slotDate,
                                startTime: shortTime(slot.startTime),
                                endTime: shortTime(slot.endTime),
                                availabilitySlotId: slot.id,
                                tutorId: slot.tutorId
                            });
                        } else {
                            openEditFreeSlotModal(slot);
                        }
                    };
                    col.appendChild(el);
                } else {
                    const lesson = item.data;
                    const height = Math.max(76, (item.end - item.start) * HOUR_HEIGHT / 60);
                    const isTrial = lesson.lessonType === 'TRIAL';
                    const badge = getLessonBadge(lesson);

                    const card = document.createElement('div');
                    card.className = `lesson-card status-${lesson.status} ${isTrial ? 'type-TRIAL' : ''}`;
                    card.style.top = `${top}px`;
                    card.style.height = `${height}px`;
                    card.style.left = `calc(${leftPct}% + 3px)`;
                    card.style.width = `calc(${widthPct}% - 6px)`;
                    card.innerHTML = `
                        <div class="lesson-time">${shortTime(lesson.startTime)} - ${shortTime(lesson.endTime)}${showTutorOnCard ? ' · ' + escapeHtml(lesson.tutorName) : ''}</div>
                        <div class="lesson-student">${escapeHtml(lesson.studentName)}${lesson.studentGrade ? ' (' + escapeHtml(lesson.studentGrade) + ')' : ''}</div>
                        <div class="lesson-footer">
                            <span class="badge ${badge.cls}">${badge.text}</span>
                            <span>${isTrial ? '0 р.' : formatMoney(lesson.priceTotal)}</span>
                        </div>
                    `;
                    card.onclick = () => openLessonModal(lesson);
                    col.appendChild(card);
                }
            });
        });
    }

    // Мобильное расписание по дням
    renderMobileSchedule(
        document.getElementById('mobile-schedule'),
        days, todayStr, lessons, slots, role, showTutorOnCard, tutorNameById
    );
}

// Компактный просмотр расписания по дням для мобильных экранов
function renderMobileSchedule(container, days, todayStr, lessons, slots, role, showTutorOnCard, tutorNameById) {
    if (!container) return;

    if (!calState.mobileDayIso || !days.some(d => d.iso === calState.mobileDayIso)) {
        calState.mobileDayIso = days.some(d => d.iso === todayStr) ? todayStr : days[0].iso;
    }

    const activeDay = days.find(d => d.iso === calState.mobileDayIso) || days[0];
    const eventsByDay = {};
    days.forEach(d => { eventsByDay[d.iso] = 0; });
    lessons.forEach(l => { if (eventsByDay[l.lessonDate] !== undefined) eventsByDay[l.lessonDate]++; });
    slots.forEach(s => { if (eventsByDay[s.slotDate] !== undefined) eventsByDay[s.slotDate]++; });

    // Объединяем занятия и свободные окна выбранного дня по порядку времени
    const dayItems = [];
    lessons.forEach(l => {
        if (l.lessonDate === activeDay.iso) dayItems.push({ kind: 'lesson', start: l.startTime, data: l });
    });
    slots.forEach(s => {
        if (s.slotDate === activeDay.iso) dayItems.push({ kind: 'slot', start: s.startTime, data: s });
    });
    dayItems.sort((a, b) => timeToMinutes(a.start) - timeToMinutes(b.start));

    const dayTitle = `${FULL_DAY_NAMES[activeDay.dow]}, ${activeDay.date.getDate()} ${MONTH_NAMES_GEN[activeDay.date.getMonth()]}`;

    container.innerHTML = `
        <div class="mobile-day-strip">
            ${days.map(d => `
                <button type="button" class="mobile-day-pill ${d.iso === todayStr ? 'today' : ''} ${d.iso === activeDay.iso ? 'active' : ''}" data-day-iso="${d.iso}">
                    <span class="mdp-dow">${DAY_NAMES[d.dow]}</span>
                    <span class="mdp-num">${d.date.getDate()}</span>
                    <span class="mdp-dot ${eventsByDay[d.iso] > 0 ? 'has-events' : ''}"></span>
                </button>
            `).join('')}
        </div>
        <div class="mobile-day-head">
            <span>${dayTitle}</span>
            <span class="mobile-day-count">${pluralEvents(dayItems.length)}</span>
        </div>
        <div class="mobile-day-list" id="mobile-day-list"></div>
    `;

    container.querySelectorAll('.mobile-day-pill').forEach(btn => {
        btn.onclick = () => {
            calState.mobileDayIso = btn.dataset.dayIso;
            renderMobileSchedule(container, days, todayStr, lessons, slots, role, showTutorOnCard, tutorNameById);
        };
    });

    const listEl = document.getElementById('mobile-day-list');
    if (dayItems.length === 0) {
        listEl.innerHTML = `<div class="mobile-empty">На этот день занятий и окон нет</div>`;
        return;
    }

    dayItems.forEach(item => {
        if (item.kind === 'slot') {
            const slot = item.data;
            const tLabel = showTutorOnCard && tutorNameById[slot.tutorId] ? ` (${tutorNameById[slot.tutorId]})` : '';
            const card = document.createElement('div');
            card.className = 'mobile-free-card';
            card.innerHTML = `
                <span>+ Свободно${escapeHtml(tLabel)}</span>
                <span class="mobile-free-time">${shortTime(slot.startTime)}–${shortTime(slot.endTime)}</span>
            `;
            card.onclick = () => {
                if (role === 'MANAGER') {
                    openAddLessonModal({
                        forceTrial: true,
                        lessonDate: slot.slotDate,
                        startTime: shortTime(slot.startTime),
                        endTime: shortTime(slot.endTime),
                        availabilitySlotId: slot.id,
                        tutorId: slot.tutorId
                    });
                } else {
                    openEditFreeSlotModal(slot);
                }
            };
            listEl.appendChild(card);
        } else {
            const lesson = item.data;
            const isTrial = lesson.lessonType === 'TRIAL';
            const badge = getLessonBadge(lesson);

            const card = document.createElement('div');
            card.className = `mobile-lesson-card status-${lesson.status} ${isTrial ? 'type-TRIAL' : ''}`;
            card.innerHTML = `
                <div class="lesson-time">${shortTime(lesson.startTime)} – ${shortTime(lesson.endTime)}${showTutorOnCard ? ' · ' + escapeHtml(lesson.tutorName) : ''}</div>
                <div style="font-size:15px;font-weight:700;color:var(--primary);">${escapeHtml(lesson.studentName)}${lesson.studentGrade ? ' (' + escapeHtml(lesson.studentGrade) + ')' : ''}</div>
                <div class="lesson-footer">
                    <span class="badge ${badge.cls}">${badge.text}</span>
                    <span>${isTrial ? '0 р.' : formatMoney(lesson.priceTotal)}</span>
                </div>
            `;
            card.onclick = () => openLessonModal(lesson);
            listEl.appendChild(card);
        }
    });
}

// Клик по карточке занятия
function openLessonModal(lesson) {
    const dateObj = new Date(lesson.lessonDate + 'T00:00:00');
    const titleDate = `${dateObj.getDate()} ${MONTH_NAMES_GEN[dateObj.getMonth()]}`;
    const isTrial = lesson.lessonType === 'TRIAL';
    const role = appState.user.role;
    const studentTitle = `${escapeHtml(lesson.studentName)}${lesson.studentGrade ? ' (' + escapeHtml(lesson.studentGrade) + ')' : ''}`;

    // Пробное занятие в планах: согласие или отказ
    if (isTrial && lesson.status === 'PLANNED') {
        openModal(`Пробное занятие: ${lesson.studentName} (${titleDate})`, `
            <div class="modal-info-card">
                <div class="modal-info-head">
                    <span>${studentTitle}</span>
                    <span class="badge badge-TRIAL">Пробное</span>
                </div>
                <div>Преподаватель: <b>${escapeHtml(lesson.tutorName)}</b></div>
                <div>Время: <b>${shortTime(lesson.startTime)}–${shortTime(lesson.endTime)}</b></div>
                <div>Стоимость: <b>Бесплатно</b></div>
            </div>
            ${role !== 'MANAGER' ? `
            <div class="modal-section">
                <div class="modal-section-title">Итог пробного занятия:</div>
                <div class="modal-actions-split" style="margin-top:0;">
                    <button type="button" class="btn btn-modal-red" id="trial-reject">Отказ (удалить)</button>
                    <button type="button" class="btn btn-modal-green" id="trial-accept">Согласие (оставить)</button>
                </div>
            </div>` : ''}
        `);

        const btnReject = document.getElementById('trial-reject');
        if (btnReject) {
            btnReject.onclick = async () => {
                if (!confirm('Удалить карточку ученика и пробное занятие?')) return;
                try {
                    await api.post(`/api/lessons/${lesson.id}/trial-result`, { decision: 'REJECTED' });
                    closeModal();
                    renderCalendar();
                } catch (err) { alert(err.message); }
            };
            document.getElementById('trial-accept').onclick = async () => {
                try {
                    await api.post(`/api/lessons/${lesson.id}/trial-result`, { decision: 'ACCEPTED' });
                    openModal('Ученик переведён в постоянные', `
                        <div class="modal-info-card">
                            Карточка <b>${escapeHtml(lesson.studentName)}</b> активирована. Настроить постоянное расписание сейчас?
                        </div>
                        <div class="modal-actions-split">
                            <button type="button" class="btn" id="later-btn">Сделать позже</button>
                            <button type="button" class="btn btn-primary" id="now-schedule-btn">Настроить расписание</button>
                        </div>
                    `);
                    document.getElementById('later-btn').onclick = () => { closeModal(); renderCalendar(); };
                    document.getElementById('now-schedule-btn').onclick = () => openRecurringModal(lesson.studentId);
                } catch (err) { alert(err.message); }
            };
        }
        return;
    }

    // Проведённое занятие: прикрепление чека
    if (!isTrial && lesson.status === 'COMPLETED' && role !== 'MANAGER') {
        openReceiptModal(lesson, titleDate);
        return;
    }

    // Обычное занятие в планах: перенос, отмена или отметка о проведении
    if (!isTrial && lesson.status === 'PLANNED' && role !== 'MANAGER') {
        openModal(`Занятие: ${lesson.studentName} (${titleDate})`, `
            <div class="modal-info-card">
                <div class="modal-info-head">
                    <span>${studentTitle}</span>
                    <span class="badge badge-PLANNED">План</span>
                </div>
                <div>Преподаватель: <b>${escapeHtml(lesson.tutorName)}</b></div>
                <div>Время: <b>${shortTime(lesson.startTime)}-${shortTime(lesson.endTime)}</b></div>
                <div class="modal-info-row">
                    <span>Стоимость: <b>${formatMoney(lesson.studentRate)}/ч</b></span>
                    <span>Итого: <b>${formatMoney(lesson.priceTotal)}</b></span>
                </div>
            </div>

            <div class="modal-section">
                <div class="modal-section-title">Перенос занятия:</div>
                <div class="reschedule-row">
                    <label class="form-group">Дата переноса:
                        <input type="date" id="res-date" value="${lesson.lessonDate}">
                    </label>
                    <label class="form-group">С:
                        <select id="res-start">${buildTimeOptions(shortTime(lesson.startTime))}</select>
                    </label>
                    <label class="form-group">До:
                        <select id="res-end">${buildTimeOptions(shortTime(lesson.endTime))}</select>
                    </label>
                    <button type="button" class="btn btn-primary" id="btn-reschedule">Перенести</button>
                </div>
            </div>

            <div id="lesson-modal-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn btn-modal-red" id="btn-cancel-lesson">Отменить</button>
                <button type="button" class="btn btn-modal-green" id="btn-complete-lesson">Проведено</button>
            </div>
        `);

        const showErr = msg => {
            const box = document.getElementById('lesson-modal-err');
            box.textContent = msg;
            box.classList.remove('hidden');
        };

        document.getElementById('btn-reschedule').onclick = async () => {
            try {
                await api.put(`/api/lessons/${lesson.id}/reschedule`, {
                    lessonDate: document.getElementById('res-date').value,
                    startTime: document.getElementById('res-start').value,
                    endTime: document.getElementById('res-end').value
                });
                closeModal();
                renderCalendar();
            } catch (e) { showErr(e.message); }
        };

        document.getElementById('btn-cancel-lesson').onclick = async () => {
            try {
                await api.put(`/api/lessons/${lesson.id}/status`, { status: 'CANCELLED' });
                closeModal();
                renderCalendar();
            } catch (e) { showErr(e.message); }
        };

        document.getElementById('btn-complete-lesson').onclick = async () => {
            try {
                const updated = await api.put(`/api/lessons/${lesson.id}/status`, { status: 'COMPLETED' });
                renderCalendar();
                openReceiptModal(updated, titleDate);
            } catch (e) { showErr(e.message); }
        };
        return;
    }

    // Просмотр уже оплаченного или отменённого занятия
    openModal(`Занятие: ${lesson.studentName} (${titleDate})`, `
        <div class="modal-info-card">
            <div class="modal-info-head">
                <span>${studentTitle}</span>
                <span class="badge badge-${lesson.status}">${STATUS_LABELS[lesson.status] || lesson.status}</span>
            </div>
            <div>Преподаватель: <b>${escapeHtml(lesson.tutorName)}</b></div>
            <div>Время: <b>${shortTime(lesson.startTime)}-${shortTime(lesson.endTime)}</b></div>
            <div>Итого: <b>${isTrial ? 'Бесплатно' : formatMoney(lesson.priceTotal)}</b></div>
        </div>
    `);
}

// Прикрепление файла чека об оплате
function openReceiptModal(lesson, titleDate) {
    const alreadyPending = lesson.paymentStatus === 'PENDING';
    const wasRejected = lesson.paymentStatus === 'REJECTED';
    const studentTitle = `${escapeHtml(lesson.studentName)}${lesson.studentGrade ? ' (' + escapeHtml(lesson.studentGrade) + ')' : ''}`;

    openModal(`Занятие: ${lesson.studentName} (${titleDate})`, `
        <div class="modal-info-card">
            <div class="modal-info-head">
                <span>${studentTitle}</span>
                <span class="badge ${alreadyPending ? 'badge-REVIEW' : (wasRejected ? 'badge-REJECTED' : 'badge-COMPLETED')}">
                    ${alreadyPending ? 'Чек на проверке' : (wasRejected ? 'Чек отклонён' : 'Ожидает оплаты')}
                </span>
            </div>
            <div>Преподаватель: <b>${escapeHtml(lesson.tutorName)}</b></div>
            <div>Время: <b>${shortTime(lesson.startTime)}-${shortTime(lesson.endTime)}</b></div>
            <div>Итого: <b>${formatMoney(lesson.priceTotal)}</b></div>
        </div>

        ${alreadyPending ? `
            <div class="modal-section" style="text-align:center;">
                <p style="margin-bottom:12px;">Чек уже загружен и ожидает подтверждения директором.</p>
                <button type="button" class="btn btn-primary" onclick="closeModal()">Понятно</button>
            </div>
        ` : `
            ${wasRejected ? `
                <div class="error-box error-box-left">
                    <div><b>Предыдущий чек был отклонён директором.</b></div>
                    ${lesson.paymentRejectReason
                        ? `<div class="reject-reason-text">Причина: ${escapeHtml(lesson.paymentRejectReason)}</div>`
                        : ''}
                    <div style="margin-top:4px;">Загрузите корректный файл чека.</div>
                </div>
            ` : ''}
            <form id="receipt-form" class="modal-section">
                <div class="modal-section-title">Оплата занятия</div>
                <div class="form-row">
                    <label class="form-group">Сумма (р.):
                        <input type="number" step="100" min="0" id="pay-amount" value="${lesson.priceTotal}" required>
                    </label>
                    <label class="form-group">Файл чека (фото / PDF):
                        <input type="file" id="pay-file" accept="image/*,.pdf" required>
                    </label>
                </div>
                <div id="pay-err" class="error-box hidden"></div>
                <div class="modal-actions-split">
                    <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                    <button type="submit" class="btn btn-modal-green">Прикрепить чек</button>
                </div>
            </form>
        `}
    `);

    const receiptForm = document.getElementById('receipt-form');
    if (receiptForm) {
        receiptForm.onsubmit = async e => {
            e.preventDefault();
            try {
                const fd = new FormData();
                fd.append('lessonId', lesson.id);
                fd.append('amount', document.getElementById('pay-amount').value);
                fd.append('file', document.getElementById('pay-file').files[0]);
                await api.upload('/api/payments', fd);
                closeModal();
                alert('Чек отправлен директору на проверку!');
                renderCalendar();
            } catch (err) {
                const box = document.getElementById('pay-err');
                box.textContent = err.message;
                box.classList.remove('hidden');
            }
        };
    }
}

// Добавить занятие / Назначить пробное
async function openAddLessonModal(opts = {}) {
    const query = opts.tutorId ? `?tutorId=${opts.tutorId}` : '';
    let students = await api.get('/api/students' + query);
    if (opts.forceTrial) {
        students = students.filter(s => s.status === 'TRIAL');
    }
    if (students.length === 0) {
        alert(opts.forceTrial
            ? 'Нет учеников в статусе «Пробный». Сначала создайте пробную карточку в разделе «Ученики».'
            : 'Сначала создайте карточку ученика в разделе «Ученики».');
        return;
    }

    const defaultStudent = (opts.availabilitySlotId && students.find(s => s.status === 'TRIAL')) || students[0];
    const studentById = {};
    students.forEach(s => { studentById[s.id] = s; });

    openModal(opts.forceTrial ? '+ Назначить пробное занятие' : '+ Добавить занятие', `
        <form id="add-lesson-form">
            <label class="form-group">Ученик:
                <select id="al-student" required>
                    ${students.map(s => `
                        <option value="${s.id}" ${Number(s.id) === Number(defaultStudent.id) ? 'selected' : ''}>
                            ${escapeHtml(s.fullName)}${s.grade ? ' (' + escapeHtml(s.grade) + ')' : ''}${s.status === 'TRIAL' ? ' [Пробный]' : ''}
                        </option>
                    `).join('')}
                </select>
            </label>
            <div class="form-row">
                <label class="form-group">Дата:
                    <input type="date" id="al-date" value="${opts.lessonDate || toIsoDate(new Date())}" required>
                </label>
                ${!opts.forceTrial ? `
                <label class="form-group">Тип занятия:
                    <input type="text" id="al-type-label" disabled>
                    <input type="hidden" id="al-type">
                </label>` : '<div></div>'}
            </div>
            <div class="form-row">
                <label class="form-group">Начало:
                    <select id="al-start">${buildTimeOptions(opts.startTime || '16:00')}</select>
                </label>
                <label class="form-group">Окончание:
                    <select id="al-end">${buildTimeOptions(opts.endTime || '17:00')}</select>
                </label>
            </div>
            <div id="al-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                <button type="submit" class="btn btn-primary">Сохранить</button>
            </div>
        </form>
    `);

    if (!opts.forceTrial) {
        const studentSel = document.getElementById('al-student');
        const typeInput = document.getElementById('al-type');
        const typeLabel = document.getElementById('al-type-label');
        function syncLessonType() {
            const st = studentById[Number(studentSel.value)];
            const isTrialStudent = st && st.status === 'TRIAL';
            typeInput.value = isTrialStudent ? 'TRIAL' : 'REGULAR';
            typeLabel.value = isTrialStudent ? 'Бесплатное пробное' : 'Обычное';
        }
        studentSel.onchange = syncLessonType;
        syncLessonType();
    }

    document.getElementById('add-lesson-form').onsubmit = async e => {
        e.preventDefault();
        try {
            await api.post('/api/lessons', {
                studentId: Number(document.getElementById('al-student').value),
                lessonDate: document.getElementById('al-date').value,
                startTime: document.getElementById('al-start').value,
                endTime: document.getElementById('al-end').value,
                lessonType: opts.forceTrial ? 'TRIAL' : document.getElementById('al-type').value,
                availabilitySlotId: opts.availabilitySlotId || null
            });
            closeModal();
            renderCalendar();
        } catch (err) {
            const box = document.getElementById('al-err');
            box.textContent = err.message;
            box.classList.remove('hidden');
        }
    };
}

// Свободное окно
function openFreeSlotModal() {
    const isDir = appState.user.role === 'DIRECTOR';
    if (isDir && appState.tutors.length === 0) {
        alert('Сначала добавьте хотя бы одного преподавателя в разделе «Преподаватели».');
        return;
    }
    openModal('+ Добавить свободное окно', `
        <form id="slot-form">
            ${isDir ? `
            <label class="form-group">Преподаватель:
                <select id="sl-tutor" required>
                    ${appState.tutors.map(t => `<option value="${t.id}">${escapeHtml(t.fullName)}</option>`).join('')}
                </select>
            </label>` : ''}
            <label class="form-group">Дата:
                <input type="date" id="sl-date" value="${toIsoDate(new Date())}" required>
            </label>
            <div class="form-row">
                <label class="form-group">С:
                    <select id="sl-start">${buildTimeOptions('18:00')}</select>
                </label>
                <label class="form-group">До:
                    <select id="sl-end">${buildTimeOptions('19:00')}</select>
                </label>
            </div>
            <div id="sl-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                <button type="submit" class="btn btn-primary">Добавить окно</button>
            </div>
        </form>
    `);

    document.getElementById('slot-form').onsubmit = async e => {
        e.preventDefault();
        try {
            await api.post('/api/availability', {
                tutorId: isDir ? Number(document.getElementById('sl-tutor').value) : null,
                slotDate: document.getElementById('sl-date').value,
                startTime: document.getElementById('sl-start').value,
                endTime: document.getElementById('sl-end').value
            });
            closeModal();
            renderCalendar();
        } catch (err) {
            const box = document.getElementById('sl-err');
            box.textContent = err.message;
            box.classList.remove('hidden');
        }
    };
}

// Перенос / удаление свободного окна
function openEditFreeSlotModal(slot) {
    const isDir = appState.user.role === 'DIRECTOR';
    openModal('Свободное окно', `
        ${isDir ? `
        <div class="modal-info-card" style="text-align:center;">
            <button type="button" class="btn btn-primary btn-full" id="slot-book-lesson">+ Назначить занятие в это окно</button>
        </div>` : ''}
        <form id="edit-slot-form" class="modal-section">
            <div class="modal-section-title">Перенести свободное окно:</div>
            <label class="form-group">Дата:
                <input type="date" id="esl-date" value="${slot.slotDate}" required>
            </label>
            <div class="form-row">
                <label class="form-group">С:
                    <select id="esl-start">${buildTimeOptions(shortTime(slot.startTime))}</select>
                </label>
                <label class="form-group">До:
                    <select id="esl-end">${buildTimeOptions(shortTime(slot.endTime))}</select>
                </label>
            </div>
            <div id="esl-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn btn-modal-red" id="btn-del-slot">Удалить</button>
                <button type="submit" class="btn btn-primary">Сохранить</button>
            </div>
        </form>
    `);

    const bookBtn = document.getElementById('slot-book-lesson');
    if (bookBtn) {
        bookBtn.onclick = () => openAddLessonModal({
            lessonDate: slot.slotDate,
            startTime: shortTime(slot.startTime),
            endTime: shortTime(slot.endTime),
            availabilitySlotId: slot.id,
            tutorId: slot.tutorId
        });
    }

    document.getElementById('btn-del-slot').onclick = async () => {
        if (!confirm('Удалить это свободное окно?')) return;
        try {
            await api.del(`/api/availability/${slot.id}`);
            closeModal();
            renderCalendar();
        } catch (err) {
            const box = document.getElementById('esl-err');
            box.textContent = err.message;
            box.classList.remove('hidden');
        }
    };

    document.getElementById('edit-slot-form').onsubmit = async e => {
        e.preventDefault();
        try {
            await api.put(`/api/availability/${slot.id}`, {
                slotDate: document.getElementById('esl-date').value,
                startTime: document.getElementById('esl-start').value,
                endTime: document.getElementById('esl-end').value
            });
            closeModal();
            renderCalendar();
        } catch (err) {
            const box = document.getElementById('esl-err');
            box.textContent = err.message;
            box.classList.remove('hidden');
        }
    };
}

// Модалка настройки постоянного расписания (генерация на год, сохранение по кнопке «Сохранить»)
async function openRecurringModal(preselectedStudentId = null) {
    const allStudents = await api.get('/api/students');
    const students = allStudents.filter(s => s.status === 'ACTIVE');
    if (students.length === 0) {
        alert('Нет постоянных учеников для настройки расписания.');
        return;
    }
    const currentId = students.some(s => Number(s.id) === Number(preselectedStudentId))
        ? preselectedStudentId
        : students[0].id;

    async function loadForStudent(studentId) {
        const initialList = await api.get(`/api/schedules?studentId=${studentId}`);
        let draftSlots = initialList.map(s => ({
            id: s.id,
            dayOfWeek: s.dayOfWeek,
            startTime: shortTime(s.startTime),
            endTime: shortTime(s.endTime)
        }));
        const toDeleteIds = [];

        function drawModal(errMsg = '') {
            const slotsBlock = draftSlots.length > 0 ? `
                <div class="modal-info-card">
                    <div class="schedule-builder-title">Выбранные слоты:</div>
                    ${draftSlots.map((sch, idx) => `
                        <div class="modal-info-row" style="margin-top:8px;">
                            <span><b>${FULL_DAY_NAMES[sch.dayOfWeek]}</b>: ${sch.startTime} – ${sch.endTime}</span>
                            <button type="button" class="btn btn-sm btn-danger" data-remove-idx="${idx}">Удалить</button>
                        </div>
                    `).join('')}
                </div>
            ` : '';

            openModal('Постоянное расписание', `
                <label class="form-group">Ученик:
                    <select id="rec-student">
                        ${students.map(s => `<option value="${s.id}" ${Number(s.id) === Number(studentId) ? 'selected' : ''}>${escapeHtml(s.fullName)}</option>`).join('')}
                    </select>
                </label>

                ${slotsBlock}

                <div class="modal-section">
                    <div class="modal-section-title">Добавить день (занятия создадутся на год):</div>
                    <div class="schedule-slot-row" style="grid-template-columns:1.3fr 1fr 1fr;">
                        <label class="form-group">День недели:
                            <select id="rec-day">
                                ${[1, 2, 3, 4, 5, 6, 7].map(d => `<option value="${d}">${FULL_DAY_NAMES[d]}</option>`).join('')}
                            </select>
                        </label>
                        <label class="form-group">Начало:
                            <select id="rec-start">${buildTimeOptions('15:00')}</select>
                        </label>
                        <label class="form-group">Окончание:
                            <select id="rec-end">${buildTimeOptions('16:00')}</select>
                        </label>
                    </div>
                    <button type="button" class="btn btn-full" id="rec-add-btn">+ Добавить ещё занятие на неделе</button>
                </div>

                <div id="rec-err" class="error-box ${errMsg ? '' : 'hidden'}">${escapeHtml(errMsg)}</div>

                <div class="modal-actions-split">
                    <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                    <button type="button" class="btn btn-primary" id="rec-save-btn">Сохранить</button>
                </div>
            `);

            document.getElementById('rec-student').onchange = e => loadForStudent(e.target.value);

            document.querySelectorAll('[data-remove-idx]').forEach(btn => {
                btn.onclick = () => {
                    const idx = Number(btn.dataset.removeIdx);
                    const removed = draftSlots.splice(idx, 1)[0];
                    if (removed.id) toDeleteIds.push(removed.id);
                    drawModal();
                };
            });

            document.getElementById('rec-add-btn').onclick = () => {
                const dayOfWeek = Number(document.getElementById('rec-day').value);
                const startTime = document.getElementById('rec-start').value;
                const endTime = document.getElementById('rec-end').value;
                if (startTime >= endTime) {
                    drawModal('Время начала должно быть раньше окончания');
                    return;
                }
                draftSlots.push({ id: null, dayOfWeek, startTime, endTime });
                drawModal();
            };

            document.getElementById('rec-save-btn').onclick = async () => {
                try {
                    const newSlots = draftSlots.filter(s => !s.id);
                    if (newSlots.length === 0 && toDeleteIds.length === 0 && draftSlots.length === 0) {
                        const dayOfWeek = Number(document.getElementById('rec-day').value);
                        const startTime = document.getElementById('rec-start').value;
                        const endTime = document.getElementById('rec-end').value;
                        if (startTime >= endTime) {
                            drawModal('Время начала должно быть раньше окончания');
                            return;
                        }
                        newSlots.push({ dayOfWeek, startTime, endTime });
                    }

                    for (const delId of toDeleteIds) {
                        await api.del(`/api/schedules/${delId}`);
                    }
                    for (const slot of newSlots) {
                        await api.post('/api/schedules', {
                            studentId: Number(studentId),
                            dayOfWeek: slot.dayOfWeek,
                            startTime: slot.startTime,
                            endTime: slot.endTime
                        });
                    }

                    closeModal();
                    if (appState.page === 'calendar') renderCalendar();
                    else if (appState.page === 'students') renderStudents();
                } catch (err) {
                    drawModal(err.message);
                }
            };
        }

        drawModal();
    }

    await loadForStudent(currentId);
}
