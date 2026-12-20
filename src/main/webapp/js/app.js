window.appState = {
    user: null,
    page: 'calendar',
    tutors: [],
    salaryReminder: null,
    reminderDismissed: false
};

const DAY_NAMES = ['', 'ПН', 'ВТ', 'СР', 'ЧТ', 'ПТ', 'СБ', 'ВС'];
const FULL_DAY_NAMES = [
    '', 'Понедельник', 'Вторник', 'Среда',
    'Четверг', 'Пятница', 'Суббота', 'Воскресенье'
];
const MONTH_NAMES_GEN = [
    'января', 'февраля', 'марта', 'апреля', 'мая', 'июня',
    'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'
];
const ROLE_LABELS = {
    DIRECTOR: 'Директор',
    TUTOR: 'Преподаватель',
    MANAGER: 'Менеджер'
};

function escapeHtml(str) {
    if (str == null) return '';
    return String(str)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function toIsoDate(d) {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
}

function getMonday(date) {
    const d = new Date(date.getFullYear(), date.getMonth(), date.getDate());
    const diff = (d.getDay() + 6) % 7; // ПН = 0 ... ВС = 6
    d.setDate(d.getDate() - diff);
    return d;
}

function formatMoney(val) {
    return `${Math.round(Number(val || 0))} р.`;
}

function pluralEvents(count) {
    const mod10 = count % 10;
    const mod100 = count % 100;
    if (mod10 === 1 && mod100 !== 11) return `${count} событие`;
    if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return `${count} события`;
    return `${count} событий`;
}

// Список времени от 08:00 до 22:00 с шагом 15 минут
function buildTimeOptions(selected = '16:00') {
    const options = [];
    for (let h = 8; h <= 22; h++) {
        for (let m = 0; m < 60; m += 15) {
            if (h === 22 && m > 0) break;
            const val = `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
            options.push(`<option value="${val}" ${val === selected ? 'selected' : ''}>${val}</option>`);
        }
    }
    return options.join('');
}

function openModal(title, bodyHtml) {
    document.getElementById('modal-title').textContent = title;
    document.getElementById('modal-body').innerHTML = bodyHtml;
    document.getElementById('modal-overlay').classList.remove('hidden');
}

function closeModal() {
    document.getElementById('modal-overlay').classList.add('hidden');
}

function renderSidebar() {
    const role = appState.user.role;
    let items = [];
    if (role === 'TUTOR') {
        items = [
            { id: 'calendar', label: 'Расписание', icon: ICONS.calendar },
            { id: 'students', label: 'Ученики', icon: ICONS.students },
            { id: 'income', label: 'Доход', icon: ICONS.income }
        ];
    } else if (role === 'DIRECTOR') {
        items = [
            { id: 'calendar', label: 'Расписание', icon: ICONS.calendar },
            { id: 'students', label: 'Ученики', icon: ICONS.students },
            { id: 'tutors', label: 'Преподаватели', icon: ICONS.tutors },
            { id: 'salaries', label: 'Зарплаты', icon: ICONS.salaries },
            { id: 'payments', label: 'Статистика', icon: ICONS.stats }
        ];
    } else {
        items = [
            { id: 'calendar', label: 'Расписание', icon: ICONS.calendar },
            { id: 'students', label: 'Ученики', icon: ICONS.students }
        ];
    }

    const rem = appState.salaryReminder;
    const showSalaryBadge = role === 'DIRECTOR' && rem && rem.shouldNotify && rem.tutorsToPayCount > 0;

    const nav = document.getElementById('sidebar-nav');
    nav.innerHTML = items.map(it => `
        <button type="button" class="nav-item ${appState.page === it.id ? 'active' : ''}" data-page="${it.id}" title="${it.label}">
            <span class="nav-icon">${it.icon}</span>
            <span>${it.label}</span>
            ${it.id === 'salaries' && showSalaryBadge
                ? `<span class="nav-badge ${rem.hasPrevWeekUnpaid ? 'is-overdue' : 'is-sunday'}" title="${escapeHtml(rem.reason || 'Напоминание о выплате зарплат')}">${rem.tutorsToPayCount}</span>`
                : ''}
        </button>
    `).join('');

    nav.querySelectorAll('.nav-item').forEach(btn => {
        btn.addEventListener('click', () => navigate(btn.dataset.page));
    });

    const u = appState.user;
    document.getElementById('user-avatar').textContent = (u.fullName || 'П')[0].toUpperCase();
    document.getElementById('user-name').textContent = u.fullName;
    document.getElementById('user-role').textContent = ROLE_LABELS[u.role] || u.role;
}

function renderDirectorBanner() {
    const banner = document.getElementById('director-banner');
    if (!banner) return;

    const rem = appState.salaryReminder;
    const isDirector = appState.user && appState.user.role === 'DIRECTOR';
    if (!isDirector || !rem || !rem.shouldNotify || appState.reminderDismissed || appState.page === 'salaries') {
        banner.classList.add('hidden');
        banner.innerHTML = '';
        return;
    }

    const levelClass = rem.hasPrevWeekUnpaid ? 'is-overdue' : 'is-sunday';
    banner.className = `director-banner ${levelClass}`;
    banner.innerHTML = `
        <div class="director-banner-text">
            <span class="banner-dot"></span>
            <div>
                <b>${escapeHtml(rem.reason)}</b>
                <span class="banner-meta">К выплате: ${formatMoney(rem.totalUnpaidAmount)} (${rem.tutorsToPayCount} преп.)</span>
            </div>
        </div>
        <div class="director-banner-actions">
            <button type="button" class="btn btn-sm btn-primary" id="banner-go-salaries">Перейти к зарплатам</button>
            <button type="button" class="banner-close" id="banner-dismiss" title="Скрыть напоминание">✕</button>
        </div>
    `;

    document.getElementById('banner-go-salaries').onclick = () => navigate('salaries');
    document.getElementById('banner-dismiss').onclick = () => {
        appState.reminderDismissed = true;
        renderDirectorBanner();
    };
}

async function refreshDirectorReminder() {
    if (!appState.user || appState.user.role !== 'DIRECTOR') {
        appState.salaryReminder = null;
        renderDirectorBanner();
        return;
    }
    try {
        const rem = await api.get('/api/finance/reminders');
        appState.salaryReminder = rem;
        if (!rem || !rem.shouldNotify) {
            appState.reminderDismissed = false;
        }
        renderSidebar();
        renderDirectorBanner();
    } catch (err) {
        // Не блокируем интерфейс, если уведомления временно недоступны
    }
}

async function navigate(page) {
    appState.page = page;
    renderSidebar();
    renderDirectorBanner();
    document.getElementById('topbar-actions').innerHTML = '';

    if (page === 'calendar' && typeof renderCalendar === 'function') {
        await renderCalendar();
    } else if (page === 'students' && typeof renderStudents === 'function') {
        await renderStudents();
    } else if (page === 'tutors' && typeof renderTutors === 'function') {
        await renderTutors();
    } else if (page === 'income' && typeof renderIncome === 'function') {
        await renderIncome();
    } else if (page === 'salaries' && typeof renderSalaries === 'function') {
        await renderSalaries();
    } else if (page === 'payments' && typeof renderPayments === 'function') {
        await renderPayments();
    }
}

async function startApp(user) {
    appState.user = user;
    appState.tutors = [];
    appState.salaryReminder = null;
    appState.reminderDismissed = false;
    if (typeof calState !== 'undefined') calState.selectedTutorId = '';
    if (typeof studentsState !== 'undefined') {
        studentsState.tutorFilter = '';
    }
    if (user.role !== 'TUTOR') {
        appState.tutors = await api.get('/api/users?role=TUTOR');
    }
    if (user.role === 'DIRECTOR') {
        await refreshDirectorReminder();
    } else {
        renderDirectorBanner();
    }
    document.getElementById('login-screen').classList.add('hidden');
    document.getElementById('app-shell').classList.remove('hidden');
    await navigate('calendar');
}

document.addEventListener('DOMContentLoaded', async () => {
    // Закрытие модального окна только по крестику или кнопкам внутри окна
    document.getElementById('modal-close').addEventListener('click', closeModal);

    document.getElementById('login-form').addEventListener('submit', async e => {
        e.preventDefault();
        const errBox = document.getElementById('login-error');
        errBox.classList.add('hidden');
        try {
            const user = await api.post('/api/auth/login', {
                login: document.getElementById('login-input').value.trim(),
                password: document.getElementById('password-input').value
            });
            await startApp(user);
        } catch (err) {
            errBox.textContent = err.message;
            errBox.classList.remove('hidden');
        }
    });

    document.getElementById('logout-btn').addEventListener('click', async () => {
        try {
            await api.post('/api/auth/logout', {});
        } catch (err) {
            // Игнорируем ошибку, если сессия уже истекла
        }
        appState.user = null;
        appState.salaryReminder = null;
        appState.reminderDismissed = false;
        renderDirectorBanner();
        document.getElementById('password-input').value = '';
        document.getElementById('app-shell').classList.add('hidden');
        document.getElementById('login-screen').classList.remove('hidden');
    });

    try {
        const user = await api.get('/api/auth/me');
        await startApp(user);
    } catch (err) {
        document.getElementById('login-screen').classList.remove('hidden');
    }
});
