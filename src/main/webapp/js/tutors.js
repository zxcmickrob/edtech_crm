async function renderTutors() {
    document.getElementById('page-title').textContent = 'Преподаватели и сотрудники';
    document.getElementById('topbar-actions').innerHTML = `
        <button type="button" class="btn btn-primary" id="btn-new-user">+ Добавить сотрудника</button>
    `;
    document.getElementById('btn-new-user').onclick = () => openUserFormModal();

    const users = await api.get('/api/users');
    const content = document.getElementById('main-content');

    content.innerHTML = `
        <div class="cards-grid">
            ${users.map(u => `
                <div class="student-card staff-card">
                    <div class="sc-top">
                        <div class="sc-person">
                            <div class="avatar">${escapeHtml((u.fullName || 'П')[0].toUpperCase())}</div>
                            <div style="min-width:0;">
                                <div class="sc-name">${escapeHtml(u.fullName)}</div>
                                <div class="sc-subtitle">Логин: ${escapeHtml(u.login)}</div>
                                ${u.specialization ? `<div class="sc-subtitle">Предмет: <b>${escapeHtml(u.specialization)}</b></div>` : ''}
                            </div>
                        </div>
                        <span class="badge badge-PLANNED">${ROLE_LABELS[u.role] || u.role}</span>
                    </div>
                    <div class="sc-divider"></div>
                    <div class="sc-bottom">
                        <button type="button" class="btn btn-sm" data-edit-u="${u.id}">Редактировать</button>
                        ${u.id !== appState.user.id ? `<button type="button" class="btn btn-sm btn-danger" data-del-u="${u.id}">Удалить</button>` : ''}
                    </div>
                </div>
            `).join('')}
        </div>
    `;

    users.forEach(u => {
        const editBtn = content.querySelector(`[data-edit-u="${u.id}"]`);
        if (editBtn) editBtn.onclick = () => openUserFormModal(u);
        const delBtn = content.querySelector(`[data-del-u="${u.id}"]`);
        if (delBtn) delBtn.onclick = async () => {
            if (!confirm(`Удалить сотрудника «${u.fullName}»?`)) return;
            try {
                await api.del(`/api/users/${u.id}`);
                appState.tutors = await api.get('/api/users?role=TUTOR');
                renderTutors();
            } catch (err) { alert(err.message); }
        };
    });
}

function openUserFormModal(user = null) {
    const isEdit = Boolean(user);
    const fullName = user ? (user.fullName || '') : '';
    const spec = user ? (user.specialization || '') : '';

    openModal(isEdit ? 'Редактировать сотрудника' : '+ Новый сотрудник', `
        <form id="user-form">
            <label class="form-group">ФИО:
                <input type="text" id="u-name" value="${escapeHtml(fullName)}" required>
            </label>
            ${!isEdit ? `
            <div class="form-row">
                <label class="form-group">Логин для входа:
                    <input type="text" id="u-login" required>
                </label>
                <label class="form-group">Роль:
                    <select id="u-role">
                        <option value="TUTOR">Преподаватель</option>
                        <option value="MANAGER">Менеджер</option>
                        <option value="DIRECTOR">Директор</option>
                    </select>
                </label>
            </div>` : ''}
            <label class="form-group">Предмет (для репетитора):
                <input type="text" id="u-spec" placeholder="Математика / Физика" value="${escapeHtml(spec)}">
            </label>
            <label class="form-group">${isEdit ? 'Новый пароль (оставьте пустым, чтобы не менять):' : 'Пароль:'}
                <input type="password" id="u-pass" ${isEdit ? '' : 'required'}>
            </label>
            <div id="u-err" class="error-box hidden"></div>
            <div class="modal-actions-split">
                <button type="button" class="btn" onclick="closeModal()">Отмена</button>
                <button type="submit" class="btn btn-primary">Сохранить</button>
            </div>
        </form>
    `);

    document.getElementById('user-form').onsubmit = async e => {
        e.preventDefault();
        try {
            if (isEdit) {
                await api.put(`/api/users/${user.id}`, {
                    fullName: document.getElementById('u-name').value.trim(),
                    specialization: document.getElementById('u-spec').value.trim() || null,
                    password: document.getElementById('u-pass').value
                });
            } else {
                await api.post('/api/users', {
                    fullName: document.getElementById('u-name').value.trim(),
                    login: document.getElementById('u-login').value.trim(),
                    role: document.getElementById('u-role').value,
                    specialization: document.getElementById('u-spec').value.trim() || null,
                    password: document.getElementById('u-pass').value
                });
            }
            appState.tutors = await api.get('/api/users?role=TUTOR');
            closeModal();
            renderTutors();
        } catch (err) {
            const box = document.getElementById('u-err');
            box.textContent = err.message;
            box.classList.remove('hidden');
        }
    };
}
