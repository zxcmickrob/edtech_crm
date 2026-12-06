const financeState = {
    incomeWeekStart: getMonday(new Date()),
    paymentTab: 'PENDING'
};

function formatDateRu(iso) {
    if (!iso) return '—';
    const d = new Date(iso.length === 10 ? iso + 'T00:00:00' : iso);
    return d.toLocaleDateString('ru-RU');
}

// 1. Вкладка «Доход» для репетитора
async function renderIncome() {
    document.getElementById('page-title').textContent = 'Мои доходы';

    const from = new Date(financeState.incomeWeekStart);
    const to = new Date(financeState.incomeWeekStart);
    to.setDate(to.getDate() + 6);

    const data = await api.get(`/api/finance/income?from=${toIsoDate(from)}&to=${toIsoDate(to)}`);
    const st = data.stats;
    const payouts = data.payouts;
    const weekLabel = `${from.getDate()}–${to.getDate()} ${MONTH_NAMES_GEN[to.getMonth()]} ${to.getFullYear()} г.`;

    const content = document.getElementById('main-content');
    content.innerHTML = `
        <div class="finance-container">
            <div class="calendar-toolbar">
                <div class="week-nav">
                    <button type="button" class="btn btn-outline btn-icon" id="inc-prev">◀</button>
                    <span class="week-label">${weekLabel}</span>
                    <button type="button" class="btn btn-outline btn-icon" id="inc-next">▶</button>
                    <button type="button" class="btn btn-outline btn-sm" id="inc-today">Текущая неделя</button>
                </div>
            </div>

            <div class="stats-grid stats-grid-4">
                <div class="stat-card">
                    <div class="stat-label">Проведено / Отменено</div>
                    <div class="stat-value">${st.completedCount} / ${st.cancelledCount}</div>
                </div>
                <div class="stat-card">
                    <div class="stat-label">Подтверждено за неделю</div>
                    <div class="stat-value is-green">${formatMoney(st.confirmedIncome)}</div>
                </div>
                <div class="stat-card">
                    <div class="stat-label">Ожидает оплаты</div>
                    <div class="stat-value is-yellow">${formatMoney(st.pendingIncome)}</div>
                </div>
                <div class="stat-card">
                    <div class="stat-label">Накоплено к выплате</div>
                    <div class="stat-value">${formatMoney(st.unpaidBalance)}</div>
                </div>
            </div>

            <h2 class="section-heading">История выплат от директора</h2>
            <div class="table-card">
                <table class="data-table">
                    <thead>
                        <tr><th>Дата выплаты</th><th>Занятий</th><th>Сумма</th></tr>
                    </thead>
                    <tbody>
                        ${payouts.length ? payouts.map(p => `
                            <tr>
                                <td data-label="Дата выплаты" class="nowrap">${formatDateRu(p.paidAt)}</td>
                                <td data-label="Занятий">${p.lessonsCount}</td>
                                <td data-label="Сумма" class="nowrap"><b>${formatMoney(p.amount)}</b></td>
                            </tr>
                        `).join('') : '<tr><td colspan="3" class="empty-cell">Выплат пока не было</td></tr>'}
                    </tbody>
                </table>
            </div>
        </div>
    `;

    document.getElementById('inc-prev').onclick = () => { financeState.incomeWeekStart.setDate(financeState.incomeWeekStart.getDate() - 7); renderIncome(); };
    document.getElementById('inc-next').onclick = () => { financeState.incomeWeekStart.setDate(financeState.incomeWeekStart.getDate() + 7); renderIncome(); };
    document.getElementById('inc-today').onclick = () => { financeState.incomeWeekStart = getMonday(new Date()); renderIncome(); };
}

// 2. Вкладка «Статистика / Подтверждение платежей» для директора
async function renderPayments() {
    document.getElementById('page-title').textContent = 'Подтверждение платежей';

    const data = await api.get(`/api/payments?status=${financeState.paymentTab}`);
    const st = data.stats;
    const rows = data.payments;

    const content = document.getElementById('main-content');
    content.innerHTML = `
        <div class="finance-container">
            <div class="stats-grid">
                <div class="stat-card">
                    <div class="stat-label">Требуют подтверждения</div>
                    <div class="stat-value">${formatMoney(st.pendingTotal)}</div>
                </div>
                <div class="stat-card">
                    <div class="stat-label">Подтверждено на этой неделе</div>
                    <div class="stat-value">${formatMoney(st.confirmedWeekTotal)}</div>
                </div>
                <div class="stat-card">
                    <div class="stat-label">Чистая прибыль</div>
                    <div class="stat-value">${formatMoney(st.netProfit)}</div>
                </div>
            </div>

            <div class="tabs">
                <button type="button" class="tab-btn ${financeState.paymentTab === 'PENDING' ? 'active' : ''}" data-tab="PENDING">
                    На проверке (${st.pendingCount})
                </button>
                <button type="button" class="tab-btn ${financeState.paymentTab === 'CONFIRMED' ? 'active' : ''}" data-tab="CONFIRMED">
                    Подтверждённые (${st.confirmedCount})
                </button>
                <button type="button" class="tab-btn ${financeState.paymentTab === 'ALL' ? 'active' : ''}" data-tab="ALL">
                    Все операции
                </button>
            </div>

            <div class="table-card">
                <table class="data-table">
                    <thead>
                        <tr>
                            <th>Дата занятия</th>
                            <th>Преподаватель</th>
                            <th>Ученик</th>
                            <th>Сумма перевода</th>
                            <th>Дата оплаты</th>
                            <th>Чек</th>
                            <th>Действие</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${rows.length ? rows.map(r => `
                            <tr>
                                <td data-label="Дата занятия" class="nowrap">${formatDateRu(r.lessonDate)}</td>
                                <td data-label="Преподаватель">${escapeHtml(r.tutorName)}${r.tutorSpec ? ' (' + escapeHtml(r.tutorSpec) + ')' : ''}</td>
                                <td data-label="Ученик"><b>${escapeHtml(r.studentName)}</b></td>
                                <td data-label="Сумма" class="nowrap"><b>${formatMoney(r.amount)}</b></td>
                                <td data-label="Дата оплаты" class="nowrap">${formatDateRu(r.uploadedAt)}</td>
                                <td data-label="Чек"><button type="button" class="btn btn-sm btn-outline" data-view-receipt="${escapeHtml(r.receiptPath)}">Открыть чек</button></td>
                                <td data-label="Действие">
                                    ${r.status === 'PENDING' ? `
                                        <div class="table-actions">
                                            <button type="button" class="btn btn-sm btn-success" data-confirm="${r.id}">Подтвердить</button>
                                            <button type="button" class="btn btn-sm btn-danger" data-reject="${r.id}">Отклонить</button>
                                        </div>
                                    ` : `<span class="badge ${r.status === 'CONFIRMED' ? 'badge-PAID' : 'badge-CANCELLED'}">
                                        ${r.status === 'CONFIRMED' ? 'Подтверждён' : 'Отклонён'}
                                    </span>`}
                                </td>
                            </tr>
                        `).join('') : '<tr><td colspan="7" class="empty-cell">В этой категории пока нет записей</td></tr>'}
                    </tbody>
                </table>
            </div>
        </div>
    `;

    content.querySelectorAll('.tab-btn').forEach(btn => {
        btn.onclick = () => { financeState.paymentTab = btn.dataset.tab; renderPayments(); };
    });

    content.querySelectorAll('[data-view-receipt]').forEach(btn => {
        btn.onclick = () => {
            const fileName = btn.dataset.viewReceipt;
            const url = api.fileUrl(fileName);
            const isPdf = fileName.toLowerCase().endsWith('.pdf');
            openModal('Чек об оплате', `
                <div style="text-align:center;">
                    ${isPdf
                        ? `<iframe src="${url}" style="width:100%;height:60vh;border:1.5px solid var(--border);border-radius:10px;"></iframe>`
                        : `<img src="${url}" alt="Чек" style="max-width:100%;max-height:65vh;border-radius:10px;border:1.5px solid var(--border);">`
                    }
                    <div style="margin-top:12px;">
                        <a href="${url}" target="_blank" class="btn btn-outline btn-sm" style="text-decoration:none;">Открыть файл в новой вкладке</a>
                    </div>
                </div>
            `);
        };
    });

    content.querySelectorAll('[data-confirm]').forEach(btn => {
        btn.onclick = async () => {
            try {
                await api.put(`/api/payments/${btn.dataset.confirm}/confirm`, {});
                renderPayments();
            } catch (err) { alert(err.message); }
        };
    });

    content.querySelectorAll('[data-reject]').forEach(btn => {
        btn.onclick = async () => {
            try {
                await api.put(`/api/payments/${btn.dataset.reject}/reject`, {});
                renderPayments();
            } catch (err) { alert(err.message); }
        };
    });
}

// 3. Вкладка «Зарплаты» для директора
async function renderSalaries() {
    document.getElementById('page-title').textContent = 'Зарплаты преподавателей';

    const data = await api.get('/api/finance/salaries');
    const salaries = data.salaries;
    const history = data.history;

    const content = document.getElementById('main-content');
    content.innerHTML = `
        <div class="finance-container">
            <h2 class="section-heading">Текущие начисления к выплате</h2>
            <div class="table-card" style="margin-bottom:26px;">
                <table class="data-table">
                    <thead>
                        <tr>
                            <th>Преподаватель</th>
                            <th>Подтверждённых занятий</th>
                            <th>К выплате</th>
                            <th>Действие</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${salaries.length ? salaries.map(s => `
                            <tr>
                                <td data-label="Преподаватель"><b>${escapeHtml(s.tutorName)}</b>${s.specialization ? ' (' + escapeHtml(s.specialization) + ')' : ''}</td>
                                <td data-label="Занятий">${s.lessonsCount}</td>
                                <td data-label="К выплате" class="nowrap"><b>${formatMoney(s.unpaidAmount)}</b></td>
                                <td data-label="Действие">
                                    <button type="button" class="btn btn-sm btn-success" data-pay-tutor="${s.tutorId}"
                                        ${Number(s.unpaidAmount) <= 0 ? 'disabled' : ''}>
                                        Выплатить
                                    </button>
                                </td>
                            </tr>
                        `).join('') : '<tr><td colspan="4" class="empty-cell">Преподавателей пока нет</td></tr>'}
                    </tbody>
                </table>
            </div>

            <h2 class="section-heading">История выплат</h2>
            <div class="table-card">
                <table class="data-table">
                    <thead>
                        <tr><th>Дата</th><th>Преподаватель</th><th>Занятий</th><th>Выплачено</th></tr>
                    </thead>
                    <tbody>
                        ${history.length ? history.map(h => `
                            <tr>
                                <td data-label="Дата" class="nowrap">${formatDateRu(h.paidAt)}</td>
                                <td data-label="Преподаватель">${escapeHtml(h.tutorName)}</td>
                                <td data-label="Занятий">${h.lessonsCount}</td>
                                <td data-label="Выплачено" class="nowrap"><b>${formatMoney(h.amount)}</b></td>
                            </tr>
                        `).join('') : '<tr><td colspan="4" class="empty-cell">Выплат пока не было</td></tr>'}
                    </tbody>
                </table>
            </div>
        </div>
    `;

    content.querySelectorAll('[data-pay-tutor]').forEach(btn => {
        btn.onclick = async () => {
            if (!confirm('Подтвердить выплату зарплаты и обнулить счётчик репетитора?')) return;
            try {
                await api.post('/api/finance/payouts', { tutorId: Number(btn.dataset.payTutor) });
                renderSalaries();
            } catch (err) { alert(err.message); }
        };
    });
}
