// "내 근태" page (Alpine.js component): check-in / check-out button, this month's days and correction requests.
function attendancePage() {
  'use strict';
  const A = window.Attendance;
  return {
    loaded: false,
    busy: false,
    error: '',
    me: null,
    today: null,
    clock: '',
    month: A.thisMonth(),
    days: [],
    myCorrections: [],
    correction: null,

    dateLabel: d => A.dateLabel(d),
    hm: t => A.hm(t),
    badgeClass: s => A.badgeClass(s),

    async init() {
      this.tick();
      setInterval(() => this.tick(), 1000);
      window.addEventListener('app:user-changed', () => this.reload());
      const asked = new URLSearchParams(window.location.search).get('date');
      if (/^\d{4}-\d{2}-\d{2}$/.test(asked || '')) this.month = asked.slice(0, 7);
      await App.ready;
      await this.reload();
      this.loaded = true;
      this.openAsked(asked);
    },

    tick() {
      this.clock = new Date().toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false });
    },

    async reload() {
      const me = App.currentUser();
      if (!me || !this.me || me.id !== this.me.id) this.correction = null;
      this.me = me;
      this.error = '';
      if (!me) { this.today = null; this.days = []; this.myCorrections = []; return; }
      try {
        const [today, days, mine] = await Promise.all([
          App.api('GET', '/attendance/today?userId=' + me.id),
          App.api('GET', '/attendance?userId=' + me.id + '&month=' + this.month),
          App.api('GET', '/attendance/corrections?requesterId=' + me.id)
        ]);
        this.today = today;
        this.days = days;
        this.myCorrections = mine;
      } catch (e) {
        this.error = e.message;
      }
    },

    async loadMonth() {
      if (!this.me || !this.month) return;
      try {
        this.days = await App.api('GET', '/attendance?userId=' + this.me.id + '&month=' + this.month);
        this.error = '';
      } catch (e) {
        this.error = e.message;
      }
    },

    summary() {
      const count = s => this.days.filter(d => d.status === s).length;
      const late = count('LATE') + count('LATE_EARLY_LEAVE');
      const early = count('EARLY_LEAVE') + count('LATE_EARLY_LEAVE');
      return '정상 ' + count('NORMAL') + ' · 지각 ' + late + ' · 조퇴 ' + early + ' · 결근 ' + count('ABSENT') + ' · 휴가 ' + count('VACATION') + ' · 휴일근무 ' + count('HOLIDAY_WORK');
    },

    async punch() {
      const action = this.today && this.today.checkIn ? 'check-out' : 'check-in';
      this.busy = true;
      try {
        this.today = await App.api('POST', '/attendance/' + action, { userId: this.me.id });
        this.error = '';
        await this.loadMonth();
      } catch (e) {
        this.error = e.message;
      } finally {
        this.busy = false;
      }
    },

    // Past days and today can be corrected; not vacation days, and not while one request is pending.
    canRequest(d) {
      const todayDate = this.today ? this.today.date : '';
      return d.date <= todayDate && !d.pendingCorrection && d.status !== 'VACATION' && (d.workday || d.checkIn);
    },

    // From 내 홈's "정정 신청하기" / "다시 신청" links: /attendance.html?date=2027-01-12
    openAsked(date) {
      const d = date && this.days.find(x => x.date === date);
      if (d && this.canRequest(d)) this.openCorrection(d);
    },

    openCorrection(d) {
      this.error = '';
      this.correction = {
        date: d.date,
        newCheckIn: d.checkIn ? A.hm(d.checkIn) : '',
        newCheckOut: d.checkOut ? A.hm(d.checkOut) : '',
        reason: ''
      };
    },

    async sendCorrection() {
      const c = this.correction;
      const day = this.days.find(d => d.date === c.date) || {};
      const body = { userId: this.me.id, workDate: c.date, reason: c.reason.trim() };
      // Send only the times that change.
      if (c.newCheckIn && c.newCheckIn !== A.hm(day.checkIn)) body.newCheckIn = c.newCheckIn;
      if (c.newCheckOut && c.newCheckOut !== A.hm(day.checkOut)) body.newCheckOut = c.newCheckOut;
      if (!body.newCheckIn && !body.newCheckOut) { this.error = '바꿀 출근 또는 퇴근 시각을 입력하세요.'; return; }
      if (!body.reason) { this.error = '사유를 입력하세요.'; return; }
      this.busy = true;
      try {
        await App.api('POST', '/attendance/corrections', body);
        this.correction = null;
        await this.reload();
      } catch (e) {
        this.error = e.message;
      } finally {
        this.busy = false;
      }
    },

    // While pending the record still has the old times; once decided only the requested times are known.
    changeText(c) {
      const pending = c.status === 'REQUESTED';
      const part = (label, from, to) => !to ? '' : label + ' ' + (pending ? (A.hm(from) || '없음') + ' → ' : '') + A.hm(to);
      return [part('출근', c.oldCheckIn, c.newCheckIn), part('퇴근', c.oldCheckOut, c.newCheckOut)].filter(Boolean).join(' · ');
    }
  };
}
