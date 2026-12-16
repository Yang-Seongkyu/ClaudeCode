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
    from: null,          // first month of the table, e.g. "2026-12"; null = server default (last month)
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
      await Promise.all([this.loadTable(), this.loadEnding(), this.loadProjects()]);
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
