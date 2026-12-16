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
    schedule: null, // 내 투입 일정: GET /dashboard/my-schedule

    dateLabel: d => A.dateLabel(d),
    hm: t => A.hm(t),
    badgeClass: s => A.badgeClass(s),

    async init() {
      this.tick();
      setInterval(() => this.tick(), 1000);
      window.addEventListener('app:user-changed', () => this.reload());
      await App.ready;
      await this.reload();
      this.loaded = true;
    },

    tick() {
      this.clock = new Date().toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false });
    },

    async reload() {
      const me = App.currentUser();
      if (!me || !this.me || me.id !== this.me.id) this.correction = null;
      this.me = me;
      this.error = '';
      if (!me) { this.today = null; this.days = []; this.myCorrections = []; this.schedule = null; return; }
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
      try {
        this.schedule = await App.api('GET', '/dashboard/my-schedule?userId=' + me.id);
      } catch (e) {
        this.schedule = null;
      }
    },

    monthLabel(m) {
      return m.slice(2, 4) + '년 ' + Number(m.slice(5)) + '월';
    },

    // Same colour steps as the 투입 현황 page.
    heatClass(c) {
      if (c.average === null) return 'heat-none';
      if (c.average > 100) return 'heat-over';
      if (c.average === 100) return 'heat-3';
      if (c.average >= 50) return 'heat-2';
      return c.average > 0 ? 'heat-1' : 'heat-0';
    },

    scheduleTitle(c) {
      if (c.average === null) return c.month + ' 영업일 없음';
      return [c.month + ' 평균 ' + c.average + '% · 최대 ' + c.peak + '%']
        .concat(c.assignments.map(a => '· ' + a.projectName + ' ' + a.allocation + '% (' + a.startDate + ' ~ ' + a.endDate + ')'))
        .join('\n');
    },

    // "붉은사막 물류 SI 100% (~2027-02-10) · ..." for every assignment shown in the strip.
    scheduleProjects() {
      if (!this.schedule) return '';
      const seen = new Map();
      this.schedule.months.forEach(c => c.assignments.forEach(a => seen.set(a.assignmentId, a)));
      if (seen.size === 0) return '이 기간에 배정된 프로젝트가 없어요.';
      return [...seen.values()].map(a => a.projectName + ' ' + a.allocation + '% (' + a.startDate.slice(5) + ' ~ '
        + a.endDate.slice(5) + ')').join(' · ');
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
