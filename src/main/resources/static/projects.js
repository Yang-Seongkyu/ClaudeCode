// Project management page (Alpine.js component): projects (SI/SM) and who is assigned to them.
// Loaded before Alpine, so projectsPage() exists when Alpine starts.
//
// Who may do what (checked on this page only; the server has no login yet):
//   new project ....................... 관리자 or any 팀장
//   edit project ...................... 관리자, or the 팀장 who created it
//   add / change / remove assignments . whoever may edit the project, or that project's PM
//   a PM can't change their own assignment (a 팀장 or 관리자 does that)
//   add / change / terminate contracts  관리자
//   see contract amounts .............. 관리자, the project's current PM, and the 담당 팀장
//                                       (팀장 of the PM's department; with no PM, the 팀장 who created it)
//   everyone sees the customer, contract periods and states
// A new SM term (재계약) is a new project with its own 프로젝트 번호, not another contract here.
// While no admin exists (setup mode), everyone may do everything.
function projectsPage() {
  'use strict';

  const STATUSES = [
    { code: 'PLANNED', label: '예정' },
    { code: 'IN_PROGRESS', label: '진행 중' },
    { code: 'ON_HOLD', label: '보류' },
    { code: 'COMPLETED', label: '완료' }
  ];

  function emptyProjectForm() {
    // customerId -1 = 사내 프로젝트 (no customer, 0원 contract made by the server).
    return { name: '', type: 'SI', status: 'PLANNED', startDate: '', endDate: '', description: '', customerId: 0,
      contractName: '', contractStatus: 'NEGOTIATING', contractSignedDate: '', contractAmount: '', color: '' };
  }

  // Same colors as ProjectColors.java: SI (구축) deep blues and greens, SM (유지보수) light reds and oranges. color '' = 자동.
  const PALETTES = {
    SI: ['#1f4e8c', '#2a64b0', '#17707a', '#1e6b45', '#3a4f9a', '#1d6a96', '#3c7a2e', '#163a6b'],
    SM: ['#f3a6a0', '#f5b07a', '#f2b8c6', '#f9cf8b', '#eb9a8f', '#f6b896', '#e8a3a8', '#f7c3bc']
  };

  const KINDS = [
    { code: 'INITIAL', label: '최초' },
    { code: 'CHANGE', label: '변경' },
    { code: 'WARRANTY', label: '하자보수' }
  ];

  const CONTRACT_STATUSES = [
    { code: 'NEGOTIATING', label: '협의 중' },
    { code: 'SIGNED', label: '체결' },
    { code: 'TERMINATED', label: '해지' }
  ];

  // Today in Asia/Seoul as YYYY-MM-DD, to compare with the API's dates.
  function today() {
    return new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });
  }

  function addDays(date, days) {
    const d = new Date(date + 'T00:00:00Z');
    d.setUTCDate(d.getUTCDate() + days);
    return d.toISOString().slice(0, 10);
  }

  function emptyContractForm() {
    return {
      kind: 'INITIAL', parentContractId: 0, name: '', status: 'NEGOTIATING', signedDate: '',
      startDate: '', endDate: '', amount: '', terminatedDate: '', memo: ''
    };
  }

  function emptyAssignmentForm() {
    return { userId: 0, role: 'MEMBER', onSite: false, allocation: 100, startDate: '', endDate: '' };
  }

  return {
    statuses: STATUSES,
    kinds: KINDS,
    contractStatuses: CONTRACT_STATUSES,
    projects: [],
    assignments: [],
    customers: [],
    contracts: [],
    cform: emptyContractForm(),
    ceditId: null,
    cedit: {},
    users: [],
    loaded: false,
    busy: false,
    error: '',
    errorAt: '', // which form the error belongs to ('a<id>' edit row, 'p<id>' add form), shown beside it
    warnings: [],
    filter: '',
    perm: { createProject: false, admin: false, leader: false },
    currentUserId: null, // reactive copy of App.currentUser().id
    form: emptyProjectForm(),
    selectedId: null,
    edit: {},
    aform: emptyAssignmentForm(),
    editingId: null,
    aedit: {},

    async init() {
      window.addEventListener('app:user-changed', () => this.sync());
      await App.ready;
      document.getElementById('current-user').addEventListener('change', () => {
        this.error = '';
        this.warnings = [];
        this.editingId = null;
      });
      await this.load();
      this.loaded = true;
      // /projects.html#12 opens project 12 (links from the customers page).
      const fromHash = Number(window.location.hash.slice(1));
      if (fromHash && this.selectedId !== fromHash && this.projects.some(p => p.id === fromHash)) this.select(fromHash);
    },

    async load() {
      try {
        [this.projects, this.assignments, this.customers, this.contracts] = await Promise.all([
          App.api('GET', '/projects'),
          App.api('GET', '/assignments'),
          App.api('GET', '/customers'),
          App.api('GET', '/contracts')
        ]);
      } catch (e) {
        this.error = '프로젝트 목록을 불러오지 못했어요. ' + e.message;
      }
      if (this.selectedId !== null && !this.projects.some(p => p.id === this.selectedId)) this.selectedId = null;
      this.sync();
    },

    // Copies users from common.js and rechecks permissions for the current user.
    sync() {
      this.users = App.users();
      const me = App.currentUser();
      const leader = Boolean(me && App.departments().some(d => d.leaderId === me.id));
      const manager = App.canManage() || leader;
      this.currentUserId = me ? me.id : null;
      this.perm = { createProject: manager, admin: App.canManage(), leader };
      if (this.selectedId !== null) this.resetEdit();
    },

    me() {
      return this.users.find(u => u.id === this.currentUserId) || null;
    },

    isPmOf(project) {
      const me = this.me();
      return Boolean(me && this.assignmentsOf(project.id).some(a => a.role === 'PM' && a.userId === me.id));
    },

    canEditProject(project) {
      return this.perm.admin || (this.perm.leader && project.createdBy === this.currentUserId);
    },

    canAddAssignment(project) {
      return project.status !== 'COMPLETED' && (this.canEditProject(project) || this.isPmOf(project));
    },

    canEditAssignment(project, a) {
      if (project.status === 'COMPLETED') return false;
      if (this.canEditProject(project)) return true;
      const me = this.me();
      return this.isPmOf(project) && Boolean(me) && a.userId !== me.id;
    },

    // ----- customers and contracts -----

    customerName(id) {
      const c = this.customers.find(x => x.id === id);
      return c ? c.name : '';
    },

    contractsOf(projectId) {
      return this.contracts.filter(c => c.projectId === projectId);
    },

    canManageContracts() {
      return this.perm.admin;
    },

    // 관리자, current PM, or the 담당 팀장 (팀장 of the PM's department; with no PM, the creating 팀장).
    canSeeAmount(project) {
      if (this.perm.admin) return true;
      const me = this.me();
      if (!me) return false;
      if (this.isPmOf(project)) return true;
      const pm = this.assignmentsOf(project.id).find(a => a.role === 'PM');
      if (pm) {
        const pmUser = this.users.find(u => u.id === pm.userId);
        const dept = pmUser && App.departments().find(d => d.id === pmUser.departmentId);
        return Boolean(dept && dept.leaderId === me.id);
      }
      return this.perm.leader && project.createdBy === me.id;
    },

    // The customer can change only while every contract is still 협의 중.
    customerLocked(project) {
      return this.contractsOf(project.id).some(c => c.status !== 'NEGOTIATING');
    },

    // Current signed contracts: the latest signed change replaces its original.
    currentContracts(projectId) {
      return this.contractsOf(projectId).filter(c => c.status === 'SIGNED' && !c.superseded);
    },

    contractTotal(projectId) {
      return this.currentContracts(projectId).reduce((sum, c) => sum + (c.amount || 0), 0);
    },

    won(amount) {
      return amount === null || amount === undefined ? '미정' : amount.toLocaleString('ko-KR') + '원';
    },

    // "계약 미입력" for a customer project with no contract at all (made before every project needed one);
    // "체결 계약 없음" for a running project with no signed contract covering today; "곧 만료" when the
    // one(s) covering today all end within 30 days.
    contractAlert(project) {
      if (!project.internal && project.status !== 'COMPLETED' && this.contractsOf(project.id).length === 0) {
        return '계약 미입력';
      }
      if (project.status !== 'IN_PROGRESS') return '';
      const t = today();
      const covering = this.currentContracts(project.id).filter(c => c.startDate <= t && c.endDate >= t);
      if (covering.length === 0) return '체결 계약 없음';
      const lastEnd = covering.map(c => c.endDate).sort().pop();
      return lastEnd <= addDays(t, 30) ? '곧 만료' : '';
    },

    contractState(c) {
      if (c.status === 'NEGOTIATING' && c.endDate < today()) return '협의 중 (기간 지남)';
      if (c.status === 'TERMINATED') return '해지 ' + (c.terminatedDate || '');
      if (c.status === 'SIGNED' && c.endDate < today()) return '체결 (종료)';
      return c.statusLabel;
    },

    contractLabel(id) {
      const c = this.contracts.find(x => x.id === id);
      return c ? c.kindLabel + ' · ' + c.name : '계약 ' + id;
    },

    parentChoices(projectId, selfId) {
      return this.contractsOf(projectId).filter(c => c.kind !== 'CHANGE' && c.id !== selfId);
    },

    contractBody(f, original) {
      const body = {};
      const changed = (key, value) => !original || value !== (original[key] === null ? '' : original[key]);
      if (changed('kind', f.kind)) body.kind = f.kind;
      if (f.kind === 'CHANGE' && f.parentContractId && (!original || f.parentContractId !== original.parentContractId)) {
        body.parentContractId = f.parentContractId;
      }
      if (changed('name', f.name.trim())) body.name = f.name.trim();
      if (changed('status', f.status)) body.status = f.status;
      ['startDate', 'endDate'].forEach(k => { if (f[k] && changed(k, f[k])) body[k] = f[k]; });
      if (changed('signedDate', f.signedDate)) {
        if (f.signedDate) body.signedDate = f.signedDate; else body.clearSignedDate = true;
      }
      const amount = f.amount === '' || f.amount === null ? null : Number(f.amount);
      if (!original || amount !== original.amount) {
        if (amount === null) { if (original) body.clearAmount = true; } else body.amount = amount;
      }
      if (f.status === 'TERMINATED' && f.terminatedDate && changed('terminatedDate', f.terminatedDate)) {
        body.terminatedDate = f.terminatedDate;
      }
      if (changed('memo', f.memo.trim())) body.memo = f.memo.trim();
      return body;
    },

    async addContract(p) {
      const f = this.cform;
      if (!f.name.trim()) { this.error = '계약명을 입력하세요.'; return; }
      if (!f.startDate || !f.endDate) { this.error = '계약 시작일과 종료일을 입력하세요.'; return; }
      if (f.kind === 'CHANGE' && !f.parentContractId) { this.error = '변경 계약은 원계약을 고르세요.'; return; }
      const body = this.contractBody(f, null);
      if (!body.memo) delete body.memo;
      if (await this.run(() => App.api('POST', '/projects/' + p.id + '/contracts', body))) {
        this.cform = emptyContractForm();
      }
    },

    startContractEdit(c) {
      this.error = '';
      this.cedit = {
        kind: c.kind, parentContractId: c.parentContractId || 0, name: c.name, status: c.status,
        signedDate: c.signedDate || '', startDate: c.startDate, endDate: c.endDate,
        amount: c.amount === null ? '' : c.amount, terminatedDate: c.terminatedDate || '', memo: c.memo || ''
      };
      this.ceditId = c.id;
    },

    async saveContract(c) {
      const body = this.contractBody(this.cedit, c);
      if (Object.keys(body).length === 0) { this.ceditId = null; return; }
      if (await this.run(() => App.api('PATCH', '/contracts/' + c.id, body))) this.ceditId = null;
    },

    async deleteContract(c) {
      if (!window.confirm('"' + c.name + '" 계약을 삭제할까요? 체결된 계약은 삭제 대신 해지해 주세요.')) return;
      await this.run(() => App.api('DELETE', '/contracts/' + c.id));
    },

    visibleProjects() {
      return this.filter ? this.projects.filter(p => p.status === this.filter) : this.projects;
    },

    assignmentsOf(projectId) {
      return this.assignments.filter(a => a.projectId === projectId);
    },

    pmName(projectId) {
      const pm = this.assignmentsOf(projectId).find(a => a.role === 'PM');
      return pm ? this.userName(pm.userId) : '';
    },

    memberCount(projectId) {
      return new Set(this.assignmentsOf(projectId).map(a => a.userId)).size;
    },

    userName(id) {
      const u = this.users.find(x => x.id === id);
      return u ? u.name : '직원 ' + id;
    },

    userLabel(id) {
      const u = this.users.find(x => x.id === id);
      return u ? u.name + (u.gradeLabel ? ' ' + u.gradeLabel : '') : '직원 ' + id;
    },

    // 전체 투입률: the highest total, on any one day of assignment a, of everything that
    // person is assigned to (all projects). Dates are inclusive; every assignment has an end date
    // since V9, and an empty one is still treated as open-ended for safety.
    // Totals only change on a start date, so checking each start inside a's period is enough.
    loadOf(a) {
      const END = '9999-12-31';
      const aEnd = a.endDate || END;
      const mine = this.assignments.filter(x => x.userId === a.userId
          && x.startDate <= aEnd && (x.endDate || END) >= a.startDate);
      const days = new Set([a.startDate]);
      mine.forEach(x => { if (x.startDate > a.startDate) days.add(x.startDate); });
      let peak = 0;
      days.forEach(d => {
        const total = mine.filter(x => x.startDate <= d && (x.endDate || END) >= d)
            .reduce((sum, x) => sum + x.allocation, 0);
        peak = Math.max(peak, total);
      });
      const parts = mine.map(x => this.projectName(x.projectId) + ' ' + x.allocation + '%');
      return { peak, over: peak > 100, others: mine.length > 1, detail: parts.join(' + ') };
    },

    projectName(id) {
      const p = this.projects.find(x => x.id === id);
      return p ? p.name : '프로젝트 ' + id;
    },

    period(start, end) {
      return start + ' ~ ' + (end || '미정');
    },

    select(id) {
      this.selectedId = this.selectedId === id ? null : id;
      this.editingId = null;
      this.ceditId = null;
      this.error = '';
      this.warnings = [];
      this.aform = emptyAssignmentForm();
      this.cform = emptyContractForm();
      if (this.selectedId !== null) this.resetEdit();
    },

    paletteOf(type) {
      return PALETTES[type] || PALETTES.SI;
    },

    resetEdit() {
      const p = this.projects.find(x => x.id === this.selectedId);
      if (!p) return;
      this.edit = {
        name: p.name, type: p.type, status: p.status,
        startDate: p.startDate, endDate: p.endDate || '', description: p.description || '',
        customerId: p.customerId || 0, color: p.color || ''
      };
      if (!this.aform.startDate) {
        this.aform.startDate = p.startDate;
        this.aform.endDate = p.endDate || '';
      }
    },

    // Runs an API call, shows its error or warnings, then reloads projects and assignments.
    async run(action, at = '') {
      this.busy = true;
      this.warnings = [];
      this.errorAt = '';
      try {
        const result = await action();
        this.error = '';
        if (result && Array.isArray(result.warnings)) this.warnings = result.warnings;
        await this.load();
        return true;
      } catch (e) {
        this.error = e.message;
        this.errorAt = at;
        if (at) window.alert(e.message); // assignment forms sit far below the top-of-page error
        if (e.status === 404) await this.load();
        return false;
      } finally {
        this.busy = false;
      }
    },

    async createProject() {
      const f = this.form;
      if (!f.name.trim()) { this.error = '프로젝트 이름을 입력하세요.'; return; }
      if (!f.startDate) { this.error = '시작일을 입력하세요.'; return; }
      if (!f.endDate) { this.error = '종료일을 입력하세요.'; return; }
      if (!f.customerId) { this.error = '고객사를 고르세요. 회사 내부 일이면 사내 프로젝트를 고르세요.'; return; }
      const body = { name: f.name.trim(), type: f.type, status: f.status, startDate: f.startDate, endDate: f.endDate };
      if (this.currentUserId) body.createdBy = this.currentUserId;
      if (f.description.trim()) body.description = f.description.trim();
      if (f.color) body.color = f.color;
      if (f.customerId === -1) {
        body.internal = true;
      } else {
        const amount = String(f.contractAmount).trim();
        if (f.contractStatus === 'SIGNED' && !amount) { this.error = '체결된 계약은 금액을 입력하세요.'; return; }
        body.customerId = f.customerId;
        body.contract = { status: f.contractStatus };
        if (f.contractName.trim()) body.contract.name = f.contractName.trim();
        if (f.contractSignedDate) body.contract.signedDate = f.contractSignedDate;
        if (amount) body.contract.amount = Number(amount);
      }
      let created = null;
      const ok = await this.run(async () => { created = await App.api('POST', '/projects', body); return created; });
      if (ok) {
        this.form = emptyProjectForm();
        this.select(created.id);
      }
    },

    // Sends only changed fields. A completed project accepts only a status change.
    async saveProject(p) {
      const e = this.edit;
      const changes = {};
      if (e.status !== p.status) changes.status = e.status;
      if (p.status !== 'COMPLETED') {
        if (e.name.trim() !== p.name) changes.name = e.name.trim();
        if (e.type !== p.type) changes.type = e.type;
        if (e.startDate !== p.startDate) changes.startDate = e.startDate;
        if (!e.endDate) { this.error = '프로젝트 종료일은 비울 수 없어요.'; return; }
        if (e.endDate !== p.endDate) changes.endDate = e.endDate;
        if (e.description.trim() !== (p.description || '')) changes.description = e.description.trim();
        if (e.customerId !== (p.customerId || 0)) {
          if (e.customerId) changes.customerId = e.customerId;
          else changes.clearCustomer = true;
        }
      }
      // The color may change even on a completed project.
      if (e.color !== (p.color || '')) {
        if (e.color) changes.color = e.color;
        else changes.autoColor = true;
      }
      if (Object.keys(changes).length === 0) return;
      await this.run(() => App.api('PATCH', '/projects/' + p.id, changes));
    },

    async deleteProject(p) {
      if (!window.confirm('"' + p.name + '" 프로젝트를 삭제할까요? 협의 중인 계약도 함께 지워져요.')) return;
      const ok = await this.run(() => App.api('DELETE', '/projects/' + p.id));
      if (ok) this.selectedId = null;
    },

    assignFail(p, message) {
      this.error = message;
      this.errorAt = 'p' + p.id;
      window.alert(message);
    },

    async addAssignment(p) {
      const f = this.aform;
      if (!f.userId) return this.assignFail(p, '배정할 직원을 고르세요.');
      if (!f.startDate) return this.assignFail(p, '배정 시작일을 입력하세요.');
      const body = {
        userId: f.userId, role: f.role, onSite: p.type === 'SI' && f.onSite,
        allocation: f.allocation, startDate: f.startDate
      };
      if (f.endDate) body.endDate = f.endDate;
      const ok = await this.run(() => App.api('POST', '/projects/' + p.id + '/assignments', body), 'p' + p.id);
      if (ok) {
        this.aform = emptyAssignmentForm();
        this.resetEdit();
      }
    },

    startEdit(a) {
      this.error = '';
      this.errorAt = '';
      this.aedit = {
        role: a.role, onSite: a.onSite, allocation: a.allocation,
        startDate: a.startDate, endDate: a.endDate || ''
      };
      this.editingId = a.id;
    },

    async saveAssignment(a) {
      const e = this.aedit;
      const changes = {};
      if (e.role !== a.role) changes.role = e.role;
      if (e.onSite !== a.onSite) changes.onSite = e.onSite;
      if (e.allocation !== a.allocation) changes.allocation = e.allocation;
      if (e.startDate !== a.startDate) changes.startDate = e.startDate;
      if ((e.endDate || '') !== (a.endDate || '')) {
        if (e.endDate) changes.endDate = e.endDate;
        else changes.clearEndDate = true;
      }
      if (Object.keys(changes).length === 0) { this.editingId = null; return; }
      const ok = await this.run(() => App.api('PATCH', '/assignments/' + a.id, changes), 'a' + a.id);
      if (ok) this.editingId = null;
    },

    async removeAssignment(a) {
      if (!window.confirm(this.userName(a.userId) + ' 님을 이 프로젝트 배정에서 뺄까요?')) return;
      await this.run(() => App.api('DELETE', '/assignments/' + a.id));
    }
  };
}
