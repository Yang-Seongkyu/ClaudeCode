// Department management page (Alpine.js component). Talks to the /departments REST API.
// Loaded before Alpine, so departmentsPage() exists when Alpine starts.
function departmentsPage() {
  'use strict';
  return {
    departments: [],
    users: [],
    loaded: false,
    canManage: false,
    busy: false,
    error: '',
    form: { name: '', parentId: 0, leaderId: 0 },
    editingId: null,
    edit: { name: '', parentId: 0, leaderId: 0 },

    async init() {
      window.addEventListener('app:user-changed', () => this.sync());
      await App.ready; // the header exists from here on
      // A change of "현재 사용자" clears an old error; refreshes after an edit keep it.
      document.getElementById('current-user').addEventListener('change', () => { this.error = ''; });
      this.sync();
      this.loaded = true;
    },

    // Copies the shared lists from common.js and rechecks the permission.
    sync() {
      this.departments = App.departments();
      this.users = App.users();
      this.canManage = App.canManage();
      if (!this.canManage) this.editingId = null;
      if (App.loadFailed()) this.error = '부서와 직원 목록을 불러오지 못했어요. 잠시 뒤 새로고침해 주세요.';
    },

    userName(id) {
      const u = this.users.find(x => x.id === id);
      return u ? u.name : '';
    },

    userLabel(u) {
      return u.name + (u.gradeLabel ? ' ' + u.gradeLabel : '');
    },

    // Members of this department only (not of its sub-departments), the 팀장 first.
    membersOf(d) {
      const members = this.users.filter(u => u.departmentId === d.id);
      return members.filter(u => u.id === d.leaderId).concat(members.filter(u => u.id !== d.leaderId));
    },

    metaOf(d) {
      const members = this.users.filter(u => u.departmentId === d.id).length;
      const parent = this.departments.find(p => p.id === d.parentId);
      return (parent ? '상위 ' + parent.name + ' · ' : '') + '구성원 ' + members + '명';
    },

    // Runs an API call, shows its error, and reloads everything from the server afterwards.
    async run(action) {
      this.busy = true;
      try {
        await action();
        this.error = '';
        return true;
      } catch (e) {
        this.error = e.message;
        return false;
      } finally {
        await App.refresh(); // fires app:user-changed, which calls sync()
        this.busy = false;
      }
    },

    async add() {
      const name = this.form.name.trim();
      if (!name) { this.error = '부서 이름을 입력하세요.'; return; }
      const body = { name };
      if (this.form.parentId) body.parentId = this.form.parentId;
      if (this.form.leaderId) body.leaderId = this.form.leaderId;
      const ok = await this.run(() => App.api('POST', '/departments', body));
      if (ok) {
        this.form = { name: '', parentId: 0, leaderId: 0 };
        this.$refs.newName.focus();
      }
    },

    startEdit(d) {
      this.error = '';
      this.edit = { name: d.name, parentId: d.parentId || 0, leaderId: d.leaderId || 0 };
      this.editingId = d.id;
    },

    cancelEdit() {
      this.editingId = null;
      this.error = '';
    },

    // Sends only the changed fields; 0 clears the parent or leader on the server.
    async save(d) {
      const changes = {};
      const name = this.edit.name.trim();
      if (name !== d.name) changes.name = name;
      if (this.edit.parentId !== (d.parentId || 0)) changes.parentId = this.edit.parentId;
      if (this.edit.leaderId !== (d.leaderId || 0)) changes.leaderId = this.edit.leaderId;
      if (Object.keys(changes).length === 0) { this.cancelEdit(); return; }
      const ok = await this.run(() => App.api('PATCH', '/departments/' + d.id, changes));
      if (ok) this.editingId = null;
    },

    async remove(d) {
      if (!window.confirm('"' + d.name + '" 부서를 삭제할까요?')) return;
      await this.run(() => App.api('DELETE', '/departments/' + d.id));
    }
  };
}
