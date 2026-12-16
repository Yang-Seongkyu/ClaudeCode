// Project management page (Alpine.js component): projects (SI/SM) and who is assigned to them.
// Loaded before Alpine, so projectsPage() exists when Alpine starts.
//
// Who may do what (checked on this page only; the server has no login yet):
//   new project ....................... 관리자 or any 팀장
//   edit project ...................... 관리자, or the 팀장 who created it
//   add / change / remove assignments . whoever may edit the project, or that project's PM
//   a PM can't change their own assignment (a 팀장 or 관리자 does that)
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
    return { name: '', type: 'SI', status: 'PLANNED', startDate: '', endDate: '', description: '' };
  }

  function emptyAssignmentForm() {
    return { userId: 0, role: 'MEMBER', onSite: false, allocation: 100, startDate: '', endDate: '' };
  }

  return {
    statuses: STATUSES,
    projects: [],
    assignments: [],
    users: [],
    loaded: false,
    busy: false,
    error: '',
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
    },

    async load() {
      try {
        [this.projects, this.assignments] = await Promise.all([
          App.api('GET', '/projects'),
          App.api('GET', '/assignments')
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
    // person is assigned to (all projects). Dates are inclusive; an empty end date is open-ended.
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
      this.error = '';
      this.warnings = [];
      this.aform = emptyAssignmentForm();
      if (this.selectedId !== null) this.resetEdit();
    },

    resetEdit() {
      const p = this.projects.find(x => x.id === this.selectedId);
      if (!p) return;
      this.edit = {
        name: p.name, type: p.type, status: p.status,
        startDate: p.startDate, endDate: p.endDate || '', description: p.description || ''
      };
      if (!this.aform.startDate) {
        this.aform.startDate = p.startDate;
        this.aform.endDate = p.endDate || '';
      }
    },

    // Runs an API call, shows its error or warnings, then reloads projects and assignments.
    async run(action) {
      this.busy = true;
      this.warnings = [];
      try {
        const result = await action();
        this.error = '';
        if (result && Array.isArray(result.warnings)) this.warnings = result.warnings;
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

    async createProject() {
      const f = this.form;
      if (!f.name.trim()) { this.error = '프로젝트 이름을 입력하세요.'; return; }
      if (!f.startDate) { this.error = '시작일을 입력하세요.'; return; }
      const body = { name: f.name.trim(), type: f.type, status: f.status, startDate: f.startDate };
      if (this.currentUserId) body.createdBy = this.currentUserId;
      if (f.endDate) body.endDate = f.endDate;
      if (f.description.trim()) body.description = f.description.trim();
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
        if ((e.endDate || '') !== (p.endDate || '')) {
          if (e.endDate) changes.endDate = e.endDate;
          else changes.clearEndDate = true;
        }
        if (e.description.trim() !== (p.description || '')) changes.description = e.description.trim();
      }
      if (Object.keys(changes).length === 0) return;
      await this.run(() => App.api('PATCH', '/projects/' + p.id, changes));
    },

    async deleteProject(p) {
      if (!window.confirm('"' + p.name + '" 프로젝트를 삭제할까요?')) return;
      const ok = await this.run(() => App.api('DELETE', '/projects/' + p.id));
      if (ok) this.selectedId = null;
    },

    async addAssignment(p) {
      const f = this.aform;
      if (!f.userId) { this.error = '배정할 직원을 고르세요.'; return; }
      if (!f.startDate) { this.error = '배정 시작일을 입력하세요.'; return; }
      const body = {
        userId: f.userId, role: f.role, onSite: p.type === 'SI' && f.onSite,
        allocation: f.allocation, startDate: f.startDate
      };
      if (f.endDate) body.endDate = f.endDate;
      const ok = await this.run(() => App.api('POST', '/projects/' + p.id + '/assignments', body));
      if (ok) {
        this.aform = emptyAssignmentForm();
        this.resetEdit();
      }
    },

    startEdit(a) {
      this.error = '';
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
      const ok = await this.run(() => App.api('PATCH', '/assignments/' + a.id, changes));
      if (ok) this.editingId = null;
    },

    async removeAssignment(a) {
      if (!window.confirm(this.userName(a.userId) + ' 님을 이 프로젝트 배정에서 뺄까요?')) return;
      await this.run(() => App.api('DELETE', '/assignments/' + a.id));
    }
  };
}
