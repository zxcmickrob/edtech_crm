const studentsState = {
    tutorFilter: ''
};

async function renderStudents() {
    const role = appState.user.role;
    document.getElementById('page-title').textContent = 'Список учеников';

    const actions = document.getElementById('topbar-actions');
    const filterHtml = role !== 'TUTOR' ? `
        <select id="st-tutor-filter" class="filter-select">
            <option value="">Все репетиторы</option>
            ${appState.tutors.map(t => `
                <option value="${t.id}" ${String(t.id) === String(studentsState.tutorFilter) ? 'selected' : ''}>
                    ${escapeHtml(t.fullName)}
                </option>
            `).join('')}
        </select>
    ` : '';

    actions.innerHTML = `
        ${filterHtml}
        <button type="button" class="btn btn-primary" id="btn-new-student">+ Новый ученик</button>
    `;

    const filterEl = document.getElementById('st-tutor-filter');
    if (filterEl) {
        filterEl.onchange = () => {
            studentsState.tutorFilter = filterEl.value;
            renderStudents();
        };
    }
    document.getElementById('btn-new-student').onclick = () => openStudentFormModal();

    const query = studentsState.tutorFilter ? `?tutorId=${studentsState.tutorFilter}` : '';
    const [students, schedules] = await Promise.all([
        api.get('/api/students' + query),
        api.get('/api/schedules')
    ]);

    const schedByStudent = {};
    schedules.forEach(sch => {
        if (!schedByStudent[sch.studentId]) schedByStudent[sch.studentId] = [];
        schedByStudent[sch.studentId].push(sch);
    });

    const content = document.getElementById('main-content');
    if (students.length === 0) {
        content.innerHTML = `<p style="color:var(--muted);">Учеников пока нет. Нажмите «+ Новый ученик», чтобы добавить первую карточку.</p>`;
        return;
    }

    const cardsHtml = students.map(s => {
        const slots = schedByStudent[s.id] || [];
        const slotsText = slots.length
            ? slots.map(x => `${DAY_NAMES[x.dayOfWeek]}: ${shortTime(x.startTime)} - ${shortTime(x.endTime)}`).join('<br>')
            : '<span style="color:var(--muted);font-weight:400;">Не назначено</span>';
        const isTrial = s.status === 'TRIAL';
        return `
            <div class="student-card" data-sid="${s.id}">
                <div class="sc-top">
                    <div class="sc-person">
                        <div class="sc-avatar">${escapeHtml((s.fullName || 'У')[0].toUpperCase())}</div>
                        <div style="min-width:0;">
                            <div class="sc-name">${escapeHtml(s.fullName)}</div>
                            <div class="sc-subtitle">${escapeHtml(s.grade || 'Без описания')}</div>
                        </div>
                    </div>
                    <div class="sc-sched-box">${slotsText}</div>
                </div>
                <div class="sc-divider"></div>
                <div class="sc-bottom">
                    <span class="badge ${isTrial ? 'badge-TRIAL' : 'badge-PLANNED'}">${isTrial ? 'Пробное' : 'Постоянный'}</span>
                    <span>${formatMoney(s.studentRate)}/ч</span>
                </div>
            </div>
        `;
    }).join('');

    content.innerHTML = `<div class="cards-grid">${cardsHtml}</div>`;

    const studentById = {};
    students.forEach(s => { studentById[s.id] = s; });

    content.querySelectorAll('.student-card').forEach(card => {
        card.onclick = () => {
            const st = studentById[Number(card.dataset.sid)];
            if (st) openStudentDetailModal(st, schedByStudent[st.id] || []);
        };
    });
}

// Всплывающее окно с полной информацией об ученике (как карточка занятия в расписании)
function openStudentDetailModal(student, slots) {
    const role = appState.user.role;
    const isTrial = student.status === 'TRIAL';
    const tutor = (appState.tutors || []).find(t => Number(t.id) === Number(student.tutorId));

    const canEditSchedule = !isTrial && role !== 'MANAGER';
    const canDeleteStudent = role !== 'MANAGER' || isTrial;

    openModal(`Ученик: ${student.fullName}`, `
        <div class="modal-info-card">
            <div class="modal-info-head">
                <span>${escapeHtml(student.fullName)}${student.grade ? ' (' + escapeHtml(student.grade) + ')' : ''}</span>
                <span class="badge ${isTrial ? 'badge-TRIAL' : 'badge-PLANNED'}">${isTrial ? 'Пробное' : 'Постоянный'}</span>
            </div>
            ${tutor ? `<div style="margin-bottom:10px;">Преподаватель: <b>${escapeHtml(tutor.fullName)}</b></div>` : ''}
            <div class="${canEditSchedule ? 'modal-actions-split' : ''}" style="margin-top:8px;">
                <button type="button" class="btn btn-primary ${canEditSchedule ? '' : 'btn-full'}" id="btn-edit-student">Редактировать</button>
                ${canEditSchedule ? '<button type="button" class="btn" id="btn-student-schedule">Расписание</button>' : ''}
            </div>
        </div>

        <div class="modal-section">
            <div class="modal-section-title">Стоимость</div>
            <div class="modal-rates-grid">
                <div class="modal-inner-card" style="text-align:center;">
                    <div style="font-size:12px;color:var(--muted);">Для ученика:</div>
                    <b>${formatMoney(student.studentRate)}/ч</b>
                </div>
                <div class="modal-inner-card" style="text-align:center;">
                    <div style="font-size:12px;color:var(--muted);">Ставка репетитора:</div>
                    <b>${formatMoney(student.tutorRate)}/ч</b>
                </div>
            </div>
        </div>

        <div class="modal-section">
            <div class="modal-section-title">Постоянное расписание</div>
            ${slots.length
                ? slots.map(x => `<div class="modal-slot-item">${FULL_DAY_NAMES[x.dayOfWeek]}: ${shortTime(x.startTime)} – ${shortTime(x.endTime)}</div>`).join('')
                : '<div class="modal-inner-card" style="text-align:center;color:var(--muted);">Не назначено</div>'
            }
        </div>

        <div class="modal-section">
            <div class="modal-section-title">Контакты ученика / родителя</div>
            <div class="modal-inner-card">
                <div><b>${escapeHtml(student.contactPerson || 'Ученик')}</b></div>
                <div><b>Телефон:</b> ${escapeHtml(student.phone || 'не указан')}</div>
                <div><b>Telegram:</b> ${escapeHtml(student.telegram || 'не указан')}</div>
            </div>
        </div>

        <div class="modal-section">
            <div class="modal-section-title">Комментарии</div>
            <div class="modal-inner-card">${escapeHtml(student.comment || 'Комментариев пока нет')}</div>
        </div>

        ${canDeleteStudent ? '<button type="button" class="btn btn-danger-soft btn-full" id="btn-delete-student">Удалить карточку ученика</button>' : ''}
    `);

    document.getElementById('btn-edit-student').onclick = () => openStudentFormModal(student);
    const schedBtn = document.getElementById('btn-student-schedule');
    if (schedBtn) {
        schedBtn.onclick = () => openRecurringModal(student.id);
    }
    const delBtn = document.getElementById('btn-delete-student');
    if (delBtn) {
        delBtn.onclick = async () => {
            if (!confirm(`Удалить карточку ученика «${student.fullName}» и все его занятия?`)) return;
            try {
                await api.del(`/api/students/${student.id}`);
                closeModal();
                renderStudents();
            } catch (err) {
                alert(err.message);
            }
        };
    }
}

// Форма создания и редактирования карточки ученика
function openStudentFormModal(student = null) {
    const role = appState.user.role;
    const isEdit = student !== null;

    // Репетитор при редактировании меняет только комментарий
    if (isEdit && role === 'TUTOR') {
        openModal(`Комментарий: ${student.fullName}`, `
            <form id="comment-form">
                <label class="form-group">Комментарий:
                    <textarea id="st-comment" rows="4">${escapeHtml(student.comment || '')}</textarea>
                </label>
                <div class="modal-actions-split">
                    <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                    <button type="submit" class="btn btn-primary">Сохранить</button>
                </div>
            </form>
        `);
        document.getElementById('comment-form').onsubmit = async e => {
            e.preventDefault();
            await api.put(`/api/students/${student.id}`, { comment: document.getElementById('st-comment').value });
            closeModal();
            renderStudents();
        };
        return;
    }

    if (role !== 'TUTOR' && appState.tutors.length === 0) {
        alert('Сначала добавьте хотя бы одного преподавателя в разделе «Преподаватели».');
        return;
    }

    const tutorSelect = role !== 'TUTOR' ? `
        <label class="form-group">Преподаватель:
            <select id="st-tutor" required>
                ${appState.tutors.map(t => `
                    <option value="${t.id}" ${student && student.tutorId === t.id ? 'selected' : ''}>
                        ${escapeHtml(t.fullName)}${t.specialization ? ' (' + escapeHtml(t.specialization) + ')' : ''}
                    </option>
                `).join('')}
            </select>
        </label>
    ` : '';

    const canInlineSchedule = !isEdit && role !== 'MANAGER';
    const defaultStatus = student ? student.status : (role === 'MANAGER' ? 'TRIAL' : 'ACTIVE');
    const stName = student ? (student.fullName || '') : '';
    const stGrade = student ? (student.grade || '') : '';
    const stPhone = student ? (student.phone || '') : '';
    const stTg = student ? (student.telegram || '') : '';
    const stContact = student ? (student.contactPerson || '') : '';
    const stComment = student ? (student.comment || '') : '';
    const stSRate = student && student.studentRate != null ? student.studentRate : 1500;
    const stTRate = student && student.tutorRate != null ? student.tutorRate : 1000;

    openModal(isEdit ? 'Редактировать карточку ученика' : '+ Новый ученик', `
        <form id="student-form">
            <div class="form-row">
                <label class="form-group">Имя ученика:
                    <input type="text" id="st-name" placeholder="Например: Александра" value="${escapeHtml(stName)}" required>
                </label>
                <label class="form-group">Класс и предмет/цель:
                    <input type="text" id="st-grade" placeholder="11 класс, олимпиады" value="${escapeHtml(stGrade)}">
                </label>
            </div>

            <div class="form-row">
                <label class="form-group">Телефон:
                    <input type="text" id="st-phone" placeholder="+7 999 000-00-00" value="${escapeHtml(stPhone)}">
                </label>
                <label class="form-group">Ник в Telegram / ссылка:
                    <input type="text" id="st-tg" placeholder="@alexandra_math" value="${escapeHtml(stTg)}">
                </label>
            </div>

            <div class="form-row">
                <label class="form-group">Контактное лицо (ученик / родитель):
                    <input type="text" id="st-contact" placeholder="Елена Владимировна (мама)" value="${escapeHtml(stContact)}">
                </label>
                <label class="form-group">Статус:
                    ${role === 'MANAGER' ? `
                        <input type="text" value="${defaultStatus === 'TRIAL' ? 'Пробный' : 'Постоянный'}" disabled>
                        <input type="hidden" id="st-status" value="${defaultStatus}">
                    ` : `
                        <select id="st-status">
                            <option value="ACTIVE" ${defaultStatus === 'ACTIVE' ? 'selected' : ''}>Постоянный</option>
                            <option value="TRIAL" ${defaultStatus === 'TRIAL' ? 'selected' : ''}>Пробный</option>
                        </select>
                    `}
                </label>
            </div>

            ${tutorSelect}

            <div class="form-row">
                <label class="form-group">Цена для ученика (р/ч):
                    <input type="number" step="100" min="0" id="st-srate" value="${stSRate}" required>
                </label>
                <label class="form-group">Ставка репетитора (р/ч):
                    <input type="number" step="100" min="0" id="st-trate" value="${stTRate}" required>
                </label>
            </div>

            ${canInlineSchedule ? `
            <div class="schedule-builder-box" id="st-schedule-section">
                <div class="schedule-builder-title">Постоянное расписание занятий в неделю:</div>
                <div id="st-schedule-rows"></div>
                <button type="button" class="btn btn-full" id="st-add-slot-btn">+ Добавить занятие на неделе</button>
            </div>` : ''}

            <label class="form-group">Комментарии:
                <textarea id="st-comment" rows="3" placeholder="Олимпиады, особенности подготовки...">${escapeHtml(stComment)}</textarea>
            </label>

            <div id="st-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                <button type="submit" class="btn btn-primary">${isEdit ? 'Сохранить' : 'Создать карточку ученика'}</button>
            </div>
        </form>
    `);

    if (canInlineSchedule) {
        const rowsWrap = document.getElementById('st-schedule-rows');
        const schedBox = document.getElementById('st-schedule-section');
        const statusSel = document.getElementById('st-status');

        function appendSlotRow() {
            const row = document.createElement('div');
            row.className = 'schedule-slot-row';
            row.innerHTML = `
                <label class="form-group">День недели:
                    <select class="slot-day">
                        ${[1, 2, 3, 4, 5, 6, 7].map(d => `<option value="${d}">${FULL_DAY_NAMES[d]}</option>`).join('')}
                    </select>
                </label>
                <label class="form-group">Начало:
                    <select class="slot-start">${buildTimeOptions('15:00')}</select>
                </label>
                <label class="form-group">Окончание:
                    <select class="slot-end">${buildTimeOptions('16:00')}</select>
                </label>
                <button type="button" class="btn btn-danger btn-icon slot-remove" title="Удалить слот">×</button>
            `;
            row.querySelector('.slot-remove').onclick = () => row.remove();
            rowsWrap.appendChild(row);
        }

        document.getElementById('st-add-slot-btn').onclick = appendSlotRow;
        statusSel.onchange = () => {
            schedBox.classList.toggle('hidden', statusSel.value === 'TRIAL');
        };
    }

    document.getElementById('student-form').onsubmit = async e => {
        e.preventDefault();
        const errBox = document.getElementById('st-err');
        errBox.classList.add('hidden');

        const inlineSlots = [];
        if (canInlineSchedule && document.getElementById('st-status').value === 'ACTIVE') {
            const rows = document.querySelectorAll('#st-schedule-rows .schedule-slot-row');
            for (const row of rows) {
                const dayOfWeek = Number(row.querySelector('.slot-day').value);
                const startTime = row.querySelector('.slot-start').value;
                const endTime = row.querySelector('.slot-end').value;
                if (startTime >= endTime) {
                    errBox.textContent = 'В расписании время начала должно быть раньше окончания';
                    errBox.classList.remove('hidden');
                    return;
                }
                const overlap = inlineSlots.some(s =>
                    s.dayOfWeek === dayOfWeek && s.startTime < endTime && s.endTime > startTime
                );
                if (overlap) {
                    errBox.textContent = 'Слоты постоянного расписания пересекаются между собой';
                    errBox.classList.remove('hidden');
                    return;
                }
                inlineSlots.push({ dayOfWeek, startTime, endTime });
            }
        }

        try {
            const payload = {
                fullName: document.getElementById('st-name').value.trim(),
                grade: document.getElementById('st-grade').value.trim(),
                contactPerson: document.getElementById('st-contact').value.trim(),
                phone: document.getElementById('st-phone').value.trim(),
                telegram: document.getElementById('st-tg').value.trim(),
                studentRate: Number(document.getElementById('st-srate').value),
                tutorRate: Number(document.getElementById('st-trate').value),
                tutorId: role === 'TUTOR' ? appState.user.id : Number(document.getElementById('st-tutor').value),
                status: document.getElementById('st-status').value,
                comment: document.getElementById('st-comment').value.trim()
            };

            if (isEdit) {
                await api.put(`/api/students/${student.id}`, payload);
            } else {
                const created = await api.post('/api/students', payload);
                const schedErrors = [];
                for (const slot of inlineSlots) {
                    try {
                        await api.post('/api/schedules', {
                            studentId: created.id,
                            dayOfWeek: slot.dayOfWeek,
                            startTime: slot.startTime,
                            endTime: slot.endTime
                        });
                    } catch (slotErr) {
                        schedErrors.push(`${DAY_NAMES[slot.dayOfWeek]} ${slot.startTime}-${slot.endTime}: ${slotErr.message}`);
                    }
                }
                if (schedErrors.length > 0) {
                    closeModal();
                    renderStudents();
                    alert('Карточка ученика создана, но часть слотов не добавилась:\n' + schedErrors.join('\n'));
                    return;
                }
            }
            closeModal();
            renderStudents();
        } catch (err) {
            errBox.textContent = err.message;
            errBox.classList.remove('hidden');
        }
    };
}
