// Customer management page (Alpine.js component). Talks to /customers, /projects and /contracts.
// Loaded before Alpine, so customersPage() exists when Alpine starts.
//
// Who may do what (checked on this page only; the server has no login yet):
//   register a customer, edit its contact person and memo ... 관리자 or any 팀장
//   change its name or business number, delete it ........... 관리자
//   see contract amounts ...................................... 관리자 (per project, see projects.js)
function customersPage() {
  'use strict';

  function emptyForm() {
    return { name: '', businessNumber: '', contactName: '', contactPhone: '', contactEmail: '', memo: '' };
  }

  return {
    customers: [],
    projects: [],
    contracts: [],
    expiring: [],
    loaded: false,
    busy: false,
    error: '',
    perm: { add: false, admin: false },
    form: emptyForm(),
    editingId: null,
    edit: emptyForm(),

    async init() {
      window.addEventListener('app:user-changed', () => this.sync());
      await App.ready;
      document.getElementById('current-user').addEventListener('change', () => { this.error = ''; });
      this.sync();
      await this.load();
      this.loaded = true;
    },

    sync() {
      const me = App.currentUser();
      const leader = Boolean(me && App.departments().some(d => d.leaderId === me.id));
      this.perm = { add: App.canManage() || leader, admin: App.canManage() };
      if (!this.perm.add) this.editingId = null;
    },

    async load() {
      try {
        [this.customers, this.projects, this.contracts, this.expiring] = await Promise.all([
          App.api('GET', '/customers'),
          App.api('GET', '/projects'),
          App.api('GET', '/contracts'),
          App.api('GET', '/contracts?expiringWithinDays=30')
        ]);
      } catch (e) {
        this.error = '고객사 목록을 불러오지 못했어요. ' + e.message;
      }
    },

    projectsOf(customerId) {
      return this.projects.filter(p => p.customerId === customerId);
    },

    contactOf(c) {
      const parts = [c.contactName, c.contactPhone, c.contactEmail].filter(Boolean);
      return parts.length ? '담당 ' + parts.join(' · ') : '담당자 미등록';
    },

    // Projects whose status is 진행 중; the others only appear as counts in metaOf().
    activeProjectsOf(customerId) {
      return this.projectsOf(customerId).filter(p => p.status === 'IN_PROGRESS');
    },

    period(p) {
      return p.startDate + ' ~ ' + (p.endDate || '');
    },

    // Project count by status, and for admins the total of current signed contracts (latest change only).
    metaOf(c) {
      const projects = this.projectsOf(c.id);
      let text = (c.businessNumber ? c.businessNumber + ' · ' : '') + '프로젝트 ' + projects.length + '개';
      const counts = ['IN_PROGRESS', 'PLANNED', 'ON_HOLD', 'COMPLETED']
        .map(s => projects.filter(p => p.status === s))
        .filter(list => list.length)
        .map(list => list[0].statusLabel + ' ' + list.length);
      if (counts.length) text += ' (' + counts.join(' · ') + ')';
      if (this.perm.admin) {
        const total = this.contracts
          .filter(k => k.customerId === c.id && k.status === 'SIGNED' && !k.superseded)
          .reduce((sum, k) => sum + (k.amount || 0), 0);
        text += ' · 체결 계약 ' + total.toLocaleString('ko-KR') + '원';
      }
      return text;
    },

    async run(action) {
      this.busy = true;
      try {
        await action();
        this.error = '';
        await this.load();
        return true;
      } catch (e) {
        this.error = e.message;
        if (e.status === 404) await this.load();
        return false;
      } finally {
        this.busy = false;
      }
    },

    async add() {
      const f = this.form;
      if (!f.name.trim()) { this.error = '고객사 이름을 입력하세요.'; return; }
      const body = {};
      Object.keys(f).forEach(k => { if (f[k].trim()) body[k] = f[k].trim(); });
      if (await this.run(() => App.api('POST', '/customers', body))) this.form = emptyForm();
    },

    startEdit(c) {
      this.error = '';
      this.edit = {
        name: c.name, businessNumber: c.businessNumber || '', contactName: c.contactName || '',
        contactPhone: c.contactPhone || '', contactEmail: c.contactEmail || '', memo: c.memo || ''
      };
      this.editingId = c.id;
    },

    // Sends only changed fields; "" clears an optional one.
    async save(c) {
      const changes = {};
      const fields = this.perm.admin ? Object.keys(this.edit)
        : ['contactName', 'contactPhone', 'contactEmail', 'memo'];
      fields.forEach(k => {
        const value = this.edit[k].trim();
        if (value !== (c[k] || '')) changes[k] = value;
      });
      if (Object.keys(changes).length === 0) { this.editingId = null; return; }
      if (await this.run(() => App.api('PATCH', '/customers/' + c.id, changes))) this.editingId = null;
    },

    async remove(c) {
      if (!window.confirm('"' + c.name + '" 고객사를 삭제할까요?')) return;
      await this.run(() => App.api('DELETE', '/customers/' + c.id));
    }
  };
}
