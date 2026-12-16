// Main page (내 홈). The IIFE below fills the short summaries on the "전체 메뉴" cards.
(function () {
  'use strict';

  // Fetches JSON and passes it to render; keeps the card's default text if the API is unavailable.
  function summarize(url, element, render) {
    if (!element) return;
    fetch(url)
      .then(function (res) {
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json();
      })
      .then(function (data) {
        element.textContent = render(data);
      })
      .catch(function () {
        // Keep the default description.
      });
  }

  summarize('/todos', document.getElementById('todo-summary'), function (todos) {
    if (todos.length === 0) return '아직 할 일이 없어요. 첫 할 일을 추가해 보세요.';
    const remaining = todos.filter(function (t) { return !t.done; }).length;
    return '전체 ' + todos.length + '개 중 ' + remaining + '개 남았어요.';
  });

  summarize('/users', document.getElementById('user-summary'), function (users) {
    if (users.length === 0) return '아직 등록된 직원이 없어요. 첫 직원을 등록해 보세요.';
    return '등록된 직원 ' + users.length + '명';
  });

  summarize('/departments', document.getElementById('department-summary'), function (departments) {
    if (departments.length === 0) return '아직 부서가 없어요. 첫 부서를 만들어 보세요.';
    return '부서 ' + departments.length + '개';
  });

  summarize('/projects', document.getElementById('project-summary'), function (projects) {
    if (projects.length === 0) return '아직 프로젝트가 없어요. 첫 프로젝트를 만들어 보세요.';
    const running = projects.filter(function (p) { return p.status === 'IN_PROGRESS'; }).length;
    return '프로젝트 ' + projects.length + '개 (진행 중 ' + running + '개)';
  });
})();

// 내 홈 (Alpine.js component): the current user's info, today's attendance, projects, approvals and role alerts,
// all from GET /home?viewerId=. "내 투입 일정" comes from GET /dashboard/my-schedule?userId=.
// Without login the "current user" from the header stands in for the logged-in person.
function homePage() {
  'use strict';
  const A = window.Attendance;
  return {
    loaded: false,
    busy: false,
    error: '',
    me: null,
    home: null,
    schedule: null,
    rejecting: null,   // id of the request whose reject form is open
    rejectReason: '',

    dateLabel: d => A.dateLabel(d),
    badgeClass: s => A.badgeClass(s),

    async init() {
      window.addEventListener('app:user-changed', () => this.reload());
      await App.ready;
      await this.reload();
      this.loaded = true;
    },

    async reload() {
      const me = App.currentUser();
      if (!me || !this.me || me.id !== this.me.id) this.rejecting = null;
      this.me = me;
      this.error = '';
      if (!me) { this.home = null; this.schedule = null; return; }
      try {
        this.home = await App.api('GET', '/home?viewerId=' + me.id);
      } catch (e) {
        this.home = null;
        this.error = e.message;
      }
      try {
        this.schedule = await App.api('GET', '/dashboard/my-schedule?userId=' + me.id);
      } catch (e) {
        this.schedule = null;
      }
    },

    // "대리 · 개발2팀 · 담당 프론트엔드 개발"
    meLine() {
      const m = this.home.me;
      return [m.gradeLabel, m.departmentName || '부서 없음', m.jobTitle ? '담당 ' + m.jobTitle : '']
        .filter(Boolean).join(' · ');
    },

    punchText() {
      const t = this.home.today;
      if (!t.checkIn) return '아직 출근 전';
      return A.hm(t.checkIn) + ' 출근' + (t.checkOut ? ' · ' + A.hm(t.checkOut) + ' 퇴근' : '');
    },

    // Check-in once, check-out once; nothing on a vacation day or after check-out.
    canPunch() {
      const t = this.home.today;
      return t.status !== 'VACATION' && !t.checkOut;
    },

    async punch() {
      const action = this.home.today.checkIn ? 'check-out' : 'check-in';
      this.busy = true;
      try {
        await App.api('POST', '/attendance/' + action, { userId: this.me.id });
        await this.reload();
      } catch (e) {
        this.error = e.message;
      } finally {
        this.busy = false;
      }
    },

    missedText() {
      const m = this.home.missedCheckOut;
      if (!m) return '';
      return A.dateLabel(m.date) + ' 퇴근 기록이 없어요.' + (m.correctionPending ? ' 정정 신청 중이에요.' : '');
    },

    // Same wording as 내 근태: "출근 09:17 → 08:55" while pending, the requested time once decided.
    changeText(c) {
      const pending = c.status === 'REQUESTED';
      const part = (label, from, to) => !to ? '' : label + ' ' + (pending ? (A.hm(from) || '없음') + ' → ' : '') + A.hm(to);
      return [part('출근', c.oldCheckIn, c.newCheckIn), part('퇴근', c.oldCheckOut, c.newCheckOut)].filter(Boolean).join(' · ');
    },

    nothingToShow() {
      const a = this.home.approvals;
      return a.toDecide.length === 0 && a.mine.length === 0;
    },

    hiddenOverdue() {
      return this.home.approvals.toDecide.slice(5).filter(w => w.overdue).length;
    },

    async approve(c) {
      await this.decide(c, 'approve', { approverId: this.me.id });
    },

    startReject(c) {
      this.rejecting = c.id;
      this.rejectReason = '';
    },

    async reject(c) {
      await this.decide(c, 'reject', { approverId: this.me.id, reason: this.rejectReason.trim() });
    },

    // The server checks again who may decide; a refusal shows as the error line.
    async decide(c, action, body) {
      this.busy = true;
      try {
        await App.api('POST', '/attendance/corrections/' + c.id + '/' + action, body);
        this.rejecting = null;
        await this.reload();
      } catch (e) {
        this.error = e.message;
      } finally {
        this.busy = false;
      }
    },

    typeClass(p) {
      if (p.internal) return 'badge-status';
      return p.type === 'SM' ? 'badge-sm' : 'badge-si';
    },

    hasRoleAlerts() {
      const r = this.home.roles;
      return r.leader.length > 0 || r.admin !== null
        || r.pm.some(p => p.endingAssignments > 0 || p.pmGap);
    },

    // "출근 3 / 7명 · 지각 1 · 휴가 1 · 아직 출근 기록 없음 2 · 처리 안 한 정정 2건"
    leaderText(l) {
      if (!l.workday) return '오늘은 쉬는 날이에요' + (l.undecided ? ' · 처리 안 한 정정 ' + l.undecided + '건' : '');
      const parts = ['출근 ' + l.checkedIn + ' / ' + l.members + '명'];
      if (l.late) parts.push('지각 ' + l.late);
      if (l.onVacation) parts.push('휴가 ' + l.onVacation);
      if (l.notYetIn !== null) parts.push('아직 출근 기록 없음 ' + l.notYetIn);
      if (l.correctionPending) parts.push('정정 신청 중 ' + l.correctionPending);
      if (l.undecided) parts.push('처리 안 한 정정 ' + l.undecided + '건');
      return parts.join(' · ');
    },

    adminText() {
      const a = this.home.roles.admin;
      const parts = ['30일 안에 끝나는 계약 ' + a.expiringContracts + '건'];
      if (a.noSignedContract) parts.push('체결 계약 없음 ' + a.noSignedContract + '개 프로젝트');
      if (a.noContract) parts.push('계약 미입력 ' + a.noContract + '개 프로젝트');
      return parts.join(' · ');
    },

    // ----- 내 투입 일정 (moved here from 내 근태) -----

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
    }
  };
}
