// "투입 현황" page (Alpine.js component): summary cards, people × months table, ending assignments,
// a search for people free in a period, and staffing per project. Everything is read-only.
// The server decides who may look (관리자·팀장·current PM, or everyone while no admin exists); a 403
// shows the notice instead of the page.
function dashboardPage() {
  'use strict';
  const pad = n => String(n).padStart(2, '0');
  const ymd = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  const ym = d => d.getFullYear() + '-' + pad(d.getMonth() + 1);
  const addMonths = (month, n) => {
    const [y, m] = month.split('-').map(Number);
    return ym(new Date(y, m - 1 + n, 1));
  };

  return {
    busy: false,
    forbidden: false,
    error: '',
    summary: null,
    table: null,
    mode: 'month',       // 'month' = 월별 투입률, 'year' = 연간 프로젝트
    tlFrom: null,        // first timeline month, e.g. "2026-11"; null = server default (5 months before this month)
    LANE: 18,            // px per bar lane
    timeline: null,
    timelineProject: 0,  // 0 = all projects
    from: null,          // first month of the table, e.g. "2026-12"; null = server default (5 months before this month)
    tableDept: 0,        // 0 = all, -1 = no department
    tableGrade: '',
    idleOnly: false,
    overOnly: false,
    grades: [],
    withinDays: 30,
    ending: [],
    projects: [],
    find: { start: '', end: '', allocation: 100, onSite: false, departmentId: 0, grade: '' },
    findError: '',
    found: null,

    async init() {
      window.addEventListener('app:user-changed', () => this.reload());
      await App.ready;
      try {
        this.grades = await App.api('GET', '/users/grades');
      } catch (e) {
        this.grades = [];
      }
      await this.reload();
    },

    viewerQuery() {
      const me = App.currentUser();
      return me ? 'viewerId=' + me.id : '';
    },

    departments() {
      return App.departments();
    },

    async reload() {
      this.error = '';
      this.forbidden = false;
      this.summary = null;
      this.found = null;
      try {
        this.summary = await App.api('GET', '/dashboard/summary?' + this.viewerQuery());
      } catch (e) {
        if (e.status === 403) this.forbidden = true;
        else this.error = e.message;
        return;
      }
      if (!this.find.start) this.defaultSearchPeriod();
      await Promise.all([this.loadTable(), this.loadEnding(), this.loadProjects(),
        this.mode === 'year' ? this.loadTimeline() : null]);
    },

    async run(work) {
      this.error = '';
      try {
        await work();
      } catch (e) {
        if (e.status === 403) this.forbidden = true;
        this.error = e.message;
      }
    },

    // ----- 2. people × months -----

    async loadTable() {
      await this.run(async () => {
        const q = this.viewerQuery() + (this.from ? '&from=' + this.from : '') + '&months=6';
        this.table = await App.api('GET', '/dashboard/allocations?' + q);
        this.from = this.table.months[0];
      });
    },

    shiftMonths(n) {
      this.from = addMonths(this.from, n);
      this.loadTable();
    },

    rangeLabel() {
      if (!this.table) return '';
      const m = this.table.months;
      return m[0] + ' ~ ' + m[m.length - 1];
    },

    thisMonth() {
      return this.summary ? this.summary.month : '';
    },

    monthLabel(m) {
      const [y, mm] = m.split('-');
      return (mm === '01' || m === this.table.months[0] ? y.slice(2) + '년 ' : '') + Number(mm) + '월';
    },

    visibleRows() {
      if (!this.table) return [];
      const thisMonth = this.thisMonth();
      return this.table.people.filter(r => {
        if (this.tableDept === -1 && r.departmentId !== null) return false;
        if (this.tableDept > 0 && r.departmentId !== this.tableDept) return false;
        if (this.tableGrade && r.grade !== this.tableGrade) return false;
        if (this.idleOnly && r.todayAllocation > 0) return false;
        if (this.overOnly && !r.months.some(c => c.peak > 100 && (c.month >= thisMonth || !thisMonth))) return false;
        return true;
      });
    },

    // Rows with a header row before each department, in the server's order (department name, then name).
    groups() {
      const out = [];
      let last;
      this.visibleRows().forEach(r => {
        const dept = r.departmentName || '부서 없음';
        if (dept !== last) {
          out.push({ key: 'h-' + dept, header: true, name: dept });
          last = dept;
        }
        out.push({ key: 'u-' + r.userId, header: false, row: r });
      });
      return out;
    },

    heatClass(c) {
      if (c.average === null) return 'heat-none';
      if (c.average > 100) return 'heat-over';
      if (c.average === 100) return 'heat-3';
      if (c.average >= 50) return 'heat-2';
      if (c.average > 0) return 'heat-1';
      return 'heat-0';
    },

    cellTitle(r, c) {
      const lines = [r.name + ' · ' + c.month];
      if (c.average === null) return lines.concat('영업일 없음').join('\n');
      lines.push('평균 ' + c.average + '% · 최대 ' + c.peak + '%');
      lines.push('배정 있는 영업일 ' + c.assignedDays + ' / ' + c.businessDays + '일');
      c.assignments.forEach(a => lines.push('· ' + a.projectName + ' ' + a.allocation + '%'
        + (a.role === 'PM' ? ' PM' : '') + (a.onSite ? ' 상주' : '') + ' (' + a.startDate + ' ~ ' + a.endDate + ')'));
      return lines.join('\n');
    },

    showIdleOnly() {
      this.idleOnly = true;
      this.overOnly = false;
      this.tableDept = 0;
      this.tableGrade = '';
    },

    // ----- 2-b. 연간 프로젝트 보기 (people × 12 months, moved a month at a time, one bar per assignment) -----

    setMode(mode) {
      this.mode = mode;
      if (mode === 'year' && !this.timeline) this.loadTimeline();
    },

    async loadTimeline() {
      await this.run(async () => {
        let q = this.viewerQuery() + (this.tlFrom ? '&from=' + this.tlFrom : '');
        if (this.timelineProject) q += '&projectId=' + this.timelineProject;
        this.timeline = await App.api('GET', '/dashboard/timeline?' + q);
        this.tlFrom = this.timeline.months[0];
        // A project picked for other months may not run in these.
        if (this.timelineProject && !this.timeline.projects.some(p => p.projectId === this.timelineProject)) {
          this.timelineProject = 0;
        }
      });
    },

    shiftTimeline(n) {
      this.tlFrom = addMonths(this.tlFrom, n);
      this.loadTimeline();
    },

    tlMonths() {
      return this.timeline ? this.timeline.months : [];
    },

    timelineRange() {
      const m = this.tlMonths();
      return m.length ? m[0] + ' ~ ' + m[m.length - 1] : '';
    },

    tlMonthLabel(m) {
      const [y, mm] = m.split('-');
      return (mm === '01' || m === this.tlMonths()[0] ? y.slice(2) + '년 ' : '') + Number(mm) + '월';
    },

    // Month columns sized by their number of days, so bars and month lines line up.
    monthTemplate() {
      return this.tlMonths().map(m => {
        const [y, mm] = m.split('-').map(Number);
        return new Date(y, mm, 0).getDate() + 'fr';
      }).join(' ');
    },

    // Days from the first shown day (negative before it).
    dayIndex(dateText) {
      const [y, m, d] = dateText.split('-').map(Number);
      const [fy, fm] = this.tlMonths()[0].split('-').map(Number);
      return Math.round((Date.UTC(y, m - 1, d) - Date.UTC(fy, fm - 1, 1)) / 86400000);
    },

    rangeDays() {
      const months = this.tlMonths();
      const [ly, lm] = months[months.length - 1].split('-').map(Number);
      return this.dayIndex(ly + '-' + pad(lm) + '-' + pad(new Date(ly, lm, 0).getDate())) + 1;
    },

    todayOffset() {
      if (!this.summary || !this.tlMonths().length) return null;
      const i = this.dayIndex(this.summary.date);
      const days = this.rangeDays();
      return i < 0 || i >= days ? null : (i + 0.5) / days * 100;
    },

    project(id) {
      return this.timeline ? this.timeline.projects.find(p => p.projectId === id) : null;
    },

    projectColor(id) {
      const p = this.project(id);
      return p ? p.color : '#8a9391';
    },

    // Light colors (such as SM's light reds) get dark text.
    isLight(id) {
      const c = this.projectColor(id);
      const n = parseInt(c.slice(1), 16);
      const lum = 0.299 * (n >> 16) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255);
      return lum > 160;
    },

    legendProjects() {
      if (!this.timeline) return [];
      if (!this.timelineProject) return this.timeline.projects;
      return this.timeline.projects.filter(p => p.projectId === this.timelineProject);
    },

    timelineRows() {
      if (!this.timeline) return [];
      return this.timeline.people.filter(r => {
        if (this.tableDept === -1 && r.departmentId !== null) return false;
        if (this.tableDept > 0 && r.departmentId !== this.tableDept) return false;
        return true;
      });
    },

    // Bars that overlap in time go on separate lanes (first lane that is free).
    withLanes(row) {
      const ends = [];
      const bars = row.bars.map(b => {
        const start = Math.max(0, this.dayIndex(b.startDate));
        const end = Math.min(this.rangeDays() - 1, this.dayIndex(b.endDate));
        let lane = ends.findIndex(e => e < start);
        if (lane === -1) { lane = ends.length; ends.push(end); } else ends[lane] = end;
        return Object.assign({}, b, { from: start, to: end, lane });
      });
      return { bars, lanes: Math.max(1, ends.length) };
    },

    // All projects: grouped by department like the monthly table. One project: the server's order (by 투입일).
    timelineGroups() {
      const out = [];
      let last;
      this.timelineRows().forEach(r => {
        if (!this.timelineProject) {
          const dept = r.departmentName || '부서 없음';
          if (dept !== last) {
            out.push({ key: 'h-' + dept, header: true, name: dept, lanes: 0 });
            last = dept;
          }
        }
        const laid = this.withLanes(r);
        out.push({ key: 'u-' + r.userId, header: false, row: r, bars: laid.bars, lanes: laid.lanes });
      });
      return out;
    },

    barStyle(b) {
      const days = this.rangeDays();
      return 'left:' + (b.from / days * 100) + '%;width:' + ((b.to - b.from + 1) / days * 100) + '%;top:'
        + (4 + b.lane * this.LANE) + 'px;background:' + this.projectColor(b.projectId);
    },

    barLabel(b) {
      const p = this.project(b.projectId);
      return (p ? p.name : '') + ' ' + b.allocation + '%';
    },

    barTitle(r, b) {
      const p = this.project(b.projectId);
      return [r.name + (b.role === 'PM' ? ' · PM' : '') + (b.onSite ? ' · 상주' : ''),
        (p ? p.code + ' ' + p.name : ''),
        b.startDate + ' ~ ' + b.endDate + ' (철수 예정일 포함)',
        '투입률 ' + b.allocation + '%'].join('\n');
    },

    // ----- 3. ending assignments -----

    async loadEnding() {
      await this.run(async () => {
        const data = await App.api('GET', '/dashboard/ending-assignments?' + this.viewerQuery() + '&withinDays=' + this.withinDays);
        this.ending = data.assignments;
      });
    },

    // ----- 4. availability -----

    defaultSearchPeriod() {
      // Next month, whole month.
      const [y, m] = this.summary.date.split('-').map(Number);
      this.find.start = ymd(new Date(y, m, 1));
      this.find.end = ymd(new Date(y, m + 1, 0));
    },

    async search() {
      this.findError = '';
      if (!this.find.start || !this.find.end) {
        this.findError = '시작일과 종료일을 넣어 주세요.';
        return;
      }
      if (this.find.end < this.find.start) {
        this.findError = '종료일이 시작일보다 빠릅니다.';
        return;
      }
      this.busy = true;
      try {
        const f = this.find;
        let q = this.viewerQuery() + '&start=' + f.start + '&end=' + f.end + '&allocation=' + (f.allocation || 100)
          + '&onSite=' + f.onSite;
        if (f.departmentId) q += '&departmentId=' + f.departmentId;
        if (f.grade) q += '&grade=' + encodeURIComponent(f.grade);
        this.found = await App.api('GET', '/dashboard/availability?' + q);
      } catch (e) {
        this.found = null;
        this.findError = e.message;
      } finally {
        this.busy = false;
      }
    },

    // ----- 5. projects -----

    async loadProjects() {
      await this.run(async () => {
        this.projects = (await App.api('GET', '/dashboard/projects?' + this.viewerQuery())).projects;
      });
    }
  };
}
