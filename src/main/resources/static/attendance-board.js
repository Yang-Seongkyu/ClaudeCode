// "근태 현황" page (Alpine.js component): users × days board, pending corrections and holidays.
// 관리자 sees every department; a 팀장 sees only the department(s) they lead.
// While no admin exists (setup mode), everyone is treated like an admin.
function boardPage() {
  'use strict';
  const A = window.Attendance;
  const MARKS = {
    NORMAL: '·', LATE: '지', EARLY_LEAVE: '조', LATE_EARLY_LEAVE: '지조', WORKING: '근',
    MISSING_CHECK_OUT: '?', ABSENT: '결', VACATION: '휴', HOLIDAY_WORK: '일'
  };
  return {
    loaded: false,
    busy: false,
    // Bumped on every "현재 사용자" change. App's state isn't reactive, so the permission helpers
    // read this to make Alpine redraw what depends on them.
    userVersion: 0,
    error: '',
    month: A.thisMonth(),
    departmentId: 0,
    board: null,
    pending: [],
    rejectReasons: {},
    holidays: [],
    holidayForm: { date: '', name: '' },
    legend: [
      { status: 'NORMAL', mark: MARKS.NORMAL, label: '정상' },
      { status: 'LATE', mark: MARKS.LATE, label: '지각' },
      { status: 'EARLY_LEAVE', mark: MARKS.EARLY_LEAVE, label: '조퇴' },
      { status: 'ABSENT', mark: MARKS.ABSENT, label: '결근' },
      { status: 'VACATION', mark: MARKS.VACATION, label: '휴가' },
      { status: 'MISSING_CHECK_OUT', mark: MARKS.MISSING_CHECK_OUT, label: '퇴근 기록 없음' },
      { status: 'HOLIDAY_WORK', mark: MARKS.HOLIDAY_WORK, label: '휴일근무' }
    ],

    dateLabel: d => A.dateLabel(d),
    badgeClass: s => A.badgeClass(s),
    markOf: s => (s ? MARKS[s] : '+'),

    async init() {
      window.addEventListener('app:user-changed', () => this.reload());
      await App.ready;
      await this.reload();
      this.loaded = true;
    },

    meId() {
      void this.userVersion;
      const me = App.currentUser();
      return me ? me.id : null;
    },

    isAll() {
      void this.userVersion;
      return App.canManage(); // admin, or setup mode
    },

    isAdmin() {
      void this.userVersion;
      return App.canManage();
    },

    myDepartments() {
      const all = App.departments();
      if (this.isAll()) return all;
      return all.filter(d => d.leaderId === this.meId());
    },

    allowed() {
      return this.isAll() || this.myDepartments().length > 0;
    },

    async reload() {
      this.userVersion++;
      this.error = '';
      this.board = null;
      this.pending = [];
      if (!this.allowed()) return;
      // A new current user starts from everything they may see: all departments, or the first one they lead.
      this.departmentId = this.isAll() ? 0 : this.myDepartments()[0].id;
      await Promise.all([this.loadBoard(), this.loadPending(), this.loadHolidays()]);
    },

    async loadBoard() {
      if (!this.month) return;
      const dept = this.departmentId ? '&departmentId=' + this.departmentId : '';
      try {
        this.board = await App.api('GET', '/attendance/board?month=' + this.month + dept);
      } catch (e) {
        this.error = e.message;
      }
    },

    // Pending requests of the departments this user may decide.
    async loadPending() {
      try {
        const all = await App.api('GET', '/attendance/corrections?status=REQUESTED');
        const ids = this.myDepartments().map(d => d.id);
        this.pending = this.isAll() ? all : all.filter(c => ids.includes(c.departmentId));
      } catch (e) {
        this.error = e.message;
      }
    },

    async loadHolidays() {
      if (!this.isAdmin() || !this.month) { this.holidays = []; return; }
      try {
        this.holidays = await App.api('GET', '/holidays?year=' + this.month.slice(0, 4));
      } catch (e) {
        this.error = e.message;
      }
    },

    // Nobody decides their own request, except the only admin (the server records it).
    canDecide(c) {
      void this.userVersion;
      if (c.requesterId !== this.meId()) return true;
      const admins = App.users().filter(u => u.admin);
      return admins.length === 1 && admins[0].id === this.meId();
    },

    canVacation(i) {
      return this.isAdmin() && this.board && this.board.days[i].workday;
    },

    cellTitle(r, c, i) {
      const h = this.board.days[i];
      const times = c.checkIn ? ' ' + A.hm(c.checkIn) + '~' + A.hm(c.checkOut) : '';
      return r.name + ' ' + A.dateLabel(h.date) + (h.holidayName ? ' ' + h.holidayName : '') + ' ' + (c.statusLabel || '') + times;
    },

    async toggleVacation(r, c, i) {
      const date = this.board.days[i].date;
      const on = c.status !== 'VACATION';
      if (!window.confirm(r.name + ' ' + A.dateLabel(date) + (on ? '을(를) 휴가로 지정할까요?' : ' 휴가를 풀까요?'))) return;
      await this.run(() => App.api('PUT', '/attendance/vacation',
        { actorId: this.meId(), userId: r.userId, workDate: date, vacation: on }));
    },

    async decide(c, action) {
      const reason = (this.rejectReasons[c.id] || '').trim();
      await this.run(() => App.api('POST', '/attendance/corrections/' + c.id + '/' + action,
        { approverId: this.meId(), reason: action === 'reject' ? reason : null }));
    },

    async addHoliday() {
      const f = this.holidayForm;
      if (!f.date || !f.name.trim()) { this.error = '공휴일 날짜와 이름을 입력하세요.'; return; }
      const ok = await this.run(() => App.api('POST', '/holidays', { date: f.date, name: f.name.trim() }));
      if (ok) this.holidayForm = { date: '', name: '' };
    },

    async deleteHoliday(h) {
      if (!window.confirm(A.dateLabel(h.date) + ' ' + h.name + ' 공휴일을 지울까요?')) return;
      await this.run(() => App.api('DELETE', '/holidays/' + h.date));
    },

    async run(action) {
      this.busy = true;
      try {
        await action();
        this.error = '';
        await Promise.all([this.loadBoard(), this.loadPending(), this.loadHolidays()]);
        return true;
      } catch (e) {
        this.error = e.message;
        return false;
      } finally {
        this.busy = false;
      }
    },

    changeText(c) {
      const part = (label, from, to) => to ? label + ' ' + (A.hm(from) || '없음') + ' → ' + A.hm(to) : '';
      return [part('출근', c.oldCheckIn, c.newCheckIn), part('퇴근', c.oldCheckOut, c.newCheckOut)].filter(Boolean).join(' · ');
    }
  };
}
