// Автоопределение префикса (работает и на "/", и на "/edtech_crm")
const BASE_PATH = window.location.pathname.replace(/\/(index\.html)?$/, '');

const api = {
    async request(url, options = {}) {
        const res = await fetch(BASE_PATH + url, {
            credentials: 'same-origin',
            ...options
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.error || `Ошибка сервера (${res.status})`);
        }
        return data;
    },

    get(url) {
        return this.request(url);
    },

    post(url, body) {
        return this.request(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
    },

    put(url, body) {
        return this.request(url, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });
    },

    del(url) {
        return this.request(url, { method: 'DELETE' });
    },

    upload(url, formData) {
        return this.request(url, {
            method: 'POST',
            body: formData
        });
    },

    fileUrl(fileName) {
        return `${BASE_PATH}/api/uploads/${encodeURIComponent(fileName)}`;
    }
};