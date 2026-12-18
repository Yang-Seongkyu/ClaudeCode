// User management UI that talks to the /users REST API.
// Uses App (common.js) for API calls, departments and the "현재 사용자" permission check.
(function () {
  'use strict';

  const form = document.getElementById('add-form');
  const nameInput = document.getElementById('new-name');
  const emailInput = document.getElementById('new-email');
  const phoneInput = document.getElementById('new-phone');
  const gradeSelect = document.getElementById('new-grade');
  const jobTitleInput = document.getElementById('new-job-title');
  const departmentSelect = document.getElementById('new-department');
  const adminInput = document.getElementById('new-admin');
  const readOnlyNotice = document.getElementById('read-only');
  const list = document.getElementById('user-list');
  const empty = document.getElementById('empty');
  const count = document.getElementById('count');
  const listFilter = document.getElementById('list-filter');
  const departmentFilter = document.getElementById('department-filter');
  const filteredEmpty = document.getElementById('filtered-empty');
  const errorBox = document.getElementById('error');

  let users = [];
  let grades = []; // [{code, label, rank}] from GET /users/grades, lowest first
  let editingId = null;
  let assignments = []; // all project assignments, for the PM badges
  let projects = [];    // all projects, for the PM badges

  // Same as App.api, but with messages that fit this page for 404 and 409 without a server detail.
  async function api(method, url, body) {
    try {
      return await App.api(method, url, body, { quiet: true });
    } catch (e) {
      if (e.message === '대상을 찾을 수 없습니다.') e.message = '해당 사용자를 찾을 수 없습니다.';
      if (e.message === '다른 데이터와 충돌합니다.') e.message = '이미 등록된 이메일입니다.';
      if (method !== 'GET') window.alert(e.message);
      throw e;
    }
  }

  function departments() {
    return App.departments();
  }

  // Today in Asia/Seoul, as "2027-01-05" (the server's work clock uses the same zone).
  function seoulToday() {
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());
  }

  // Projects a user is the current PM of, as in the 투입 현황 dashboard: a PM assignment that has not
  // ended yet, on a project that is planned or in progress.
  function currentPmProjects(userId) {
    const today = seoulToday();
    const ids = new Set(assignments
      .filter(a => a.userId === userId && a.role === 'PM' && !(a.endDate && a.endDate < today))
      .map(a => a.projectId));
    return projects.filter(p => ids.has(p.id) && (p.status === 'PLANNED' || p.status === 'IN_PROGRESS'));
  }

  // Assignments and projects for the PM badges. Without them the list still works, just without PM badges.
  async function loadRoles() {
    try {
      [assignments, projects] = await Promise.all([api('GET', '/assignments'), api('GET', '/projects')]);
    } catch (e) {
      assignments = [];
      projects = [];
    }
  }

  function departmentName(id) {
    const d = departments().find(x => x.id === id);
    return d ? d.name : '';
  }

  // Replaces a select's options with "없음" plus every department.
  function fillDepartmentOptions(select) {
    select.replaceChildren(
      new Option('없음', ''),
      ...departments().map(d => new Option(d.name, String(d.id)))
    );
  }

  function showError(message) {
    errorBox.textContent = message;
    errorBox.hidden = false;
  }

  function clearError() {
    errorBox.hidden = true;
    errorBox.textContent = '';
  }

  // Runs an API action; returns true on success. Shows errors and reloads the list on 404.
  async function run(action) {
    try {
      await action();
      clearError();
      return true;
    } catch (e) {
      if (e.status === 404) {
        editingId = null;
        await load();
        showError(e.message + ' 목록을 새로고침했습니다.');
      } else {
        showError(e.message);
      }
      return false;
    }
  }

  function render() {
    const canManage = App.canManage();
    form.hidden = !canManage;
    readOnlyNotice.hidden = canManage;
    if (!canManage) editingId = null;
    const shown = users.filter(u => u.id === editingId || matchesFilter(u));
    list.replaceChildren(...shown.map(u => (u.id === editingId ? renderEditor(u) : renderItem(u))));
    empty.hidden = users.length > 0;
    listFilter.hidden = users.length === 0;
    filteredEmpty.hidden = users.length === 0 || shown.length > 0;
    count.textContent = departmentFilter.value ? shown.length + '명 / 총 ' + users.length + '명' : '총 ' + users.length + '명';
  }

  // List filter: "" = everyone, "none" = no department, otherwise a department id (direct members only).
  function matchesFilter(user) {
    const value = departmentFilter.value;
    if (!value) return true;
    if (value === 'none') return !user.departmentId;
    return user.departmentId === Number(value);
  }

  // Refills the filter's departments, keeping the choice while that department still exists.
  function fillDepartmentFilter() {
    const selected = departmentFilter.value;
    departmentFilter.replaceChildren(
      new Option('전체', ''),
      ...departments().map(d => new Option(d.name, String(d.id))),
      new Option('소속 없음', 'none')
    );
    departmentFilter.value = [...departmentFilter.options].some(o => o.value === selected) ? selected : '';
  }

  departmentFilter.addEventListener('change', render);

  function renderItem(user) {
    const li = document.createElement('li');
    li.className = 'user-item';
    li.dataset.id = user.id;

    const info = document.createElement('div');
    info.className = 'user-info';

    const name = document.createElement('span');
    name.className = 'user-name';
    name.textContent = user.name;

    if (user.gradeLabel) {
      const grade = document.createElement('span');
      grade.className = 'user-grade';
      grade.textContent = user.gradeLabel;
      name.append(' ', grade);
    }

    if (user.admin) {
      const admin = document.createElement('span');
      admin.className = 'user-grade badge-admin';
      admin.textContent = '관리자';
      name.append(' ', admin);
    }

    // 팀장: "팀장" for their own department, "<부서> 팀장" for another one.
    departments().filter(d => d.leaderId === user.id).forEach(d => {
      const leader = document.createElement('span');
      leader.className = 'badge badge-leader';
      leader.textContent = (d.id === user.departmentId ? '' : d.name + ' ') + '팀장';
      leader.title = d.name + ' 팀장';
      name.append(' ', leader);
    });

    const pmOf = currentPmProjects(user.id);
    if (pmOf.length) {
      const pm = document.createElement('span');
      pm.className = 'badge badge-pm';
      pm.textContent = pmOf.length > 1 ? 'PM ' + pmOf.length : 'PM';
      pm.title = 'PM: ' + pmOf.map(p => p.name).join(', ');
      name.append(' ', pm);
    }

    const dept = document.createElement('span');
    dept.className = 'user-dept';
    dept.textContent = departmentName(user.departmentId);
    dept.hidden = !dept.textContent;

    const job = document.createElement('span');
    job.className = 'user-job';
    job.textContent = user.jobTitle || '';
    job.hidden = !user.jobTitle;

    const meta = document.createElement('span');
    meta.className = 'user-meta';
    meta.textContent = [user.email, user.phone].filter(Boolean).join(' · ');

    const created = document.createElement('span');
    created.className = 'user-created';
    created.textContent = '등록일 ' + formatDate(user.createdAt);

    info.append(name, dept, job, meta, created);

    const actions = document.createElement('div');
    actions.className = 'user-actions';

    const edit = document.createElement('button');
    edit.type = 'button';
    edit.className = 'secondary-btn';
    edit.textContent = '수정';
    edit.addEventListener('click', async () => {
      editingId = user.id;
      clearError();
      // If the grade list failed to load earlier, try again so the editor has choices
      // (and the error shows again if it still fails).
      if (grades.length === 0) await loadGrades();
      render();
      const first = list.querySelector('.user-editor input');
      if (first) first.focus();
    });

    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'delete-btn';
    del.textContent = '삭제';
    del.addEventListener('click', () => {
      if (!window.confirm('"' + user.name + '" (' + user.email + ') 사용자를 삭제할까요?')) return;
      run(async () => {
        await api('DELETE', '/users/' + user.id);
        await App.refresh(); // the deleted user may have been a 팀장 or the current user
      });
    });

    actions.append(edit, del);
    li.append(info);
    if (App.canManage()) li.append(actions);
    return li;
  }

  function renderEditor(user) {
    const li = document.createElement('li');
    li.className = 'user-item editing';
    li.dataset.id = user.id;

    const editor = document.createElement('form');
    editor.className = 'user-editor';
    editor.noValidate = true;
    editor.setAttribute('aria-label', user.name + ' 수정');

    const nameEl = field('이름', 'text', 50, user.name);
    const emailEl = field('이메일', 'email', 100, user.email);
    const phoneEl = field('전화번호', 'tel', 20, user.phone || '');
    const gradeEl = gradeField('직급', user.grade || '');
    const jobTitleEl = field('담당업무(직책)', 'text', 50, user.jobTitle || '');
    const deptEl = departmentField('부서', user.departmentId);
    const adminEl = checkboxField('관리자', user.admin);

    const actions = document.createElement('div');
    actions.className = 'user-actions';

    const save = document.createElement('button');
    save.type = 'submit';
    save.textContent = '저장';

    const cancel = document.createElement('button');
    cancel.type = 'button';
    cancel.className = 'secondary-btn';
    cancel.textContent = '취소';
    cancel.addEventListener('click', stopEditing);

    actions.append(save, cancel);
    editor.append(nameEl.wrap, emailEl.wrap, phoneEl.wrap, gradeEl.wrap, jobTitleEl.wrap, deptEl.wrap, adminEl.wrap, actions);

    editor.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') { e.preventDefault(); stopEditing(); }
    });
    editor.addEventListener('submit', (e) => {
      e.preventDefault();
      // Send only the fields that changed.
      const changes = {};
      const newName = nameEl.input.value.trim();
      const newEmail = emailEl.input.value.trim();
      const newPhone = phoneEl.input.value.trim();
      if (newName !== user.name) changes.name = newName;
      if (newEmail !== user.email) changes.email = newEmail;
      const newGrade = gradeEl.input.value;
      const newJobTitle = jobTitleEl.input.value.trim();
      if (newPhone !== (user.phone || '')) changes.phone = newPhone;
      if (newGrade !== (user.grade || '')) changes.grade = newGrade;
      if (newJobTitle !== (user.jobTitle || '')) changes.jobTitle = newJobTitle;
      // 0 tells the server to clear the department.
      const newDept = Number(deptEl.input.value) || 0;
      if (newDept !== (user.departmentId || 0)) changes.departmentId = newDept;
      if (adminEl.input.checked !== Boolean(user.admin)) changes.admin = adminEl.input.checked;
      if (Object.keys(changes).length === 0) { stopEditing(); return; }

      save.disabled = true;
      run(async () => {
        const updated = await api('PATCH', '/users/' + user.id, changes);
        users = users.map(u => (u.id === updated.id ? updated : u));
        editingId = null;
        await App.refresh(); // the admin flag or a department may have changed the header
      }).then(() => { save.disabled = false; });
    });

    li.append(editor);
    return li;
  }

  function field(label, type, maxLength, value) {
    const wrap = document.createElement('label');
    wrap.className = 'field';
    const text = document.createElement('span');
    text.textContent = label;
    const input = document.createElement('input');
    input.type = type;
    input.maxLength = maxLength;
    input.value = value;
    wrap.append(text, input);
    return { wrap, input };
  }

  function departmentField(label, value) {
    const wrap = document.createElement('label');
    wrap.className = 'field';
    const text = document.createElement('span');
    text.textContent = label;
    const input = document.createElement('select');
    fillDepartmentOptions(input);
    input.value = value ? String(value) : '';
    wrap.append(text, input);
    return { wrap, input };
  }

  function checkboxField(label, checked) {
    const wrap = document.createElement('label');
    wrap.className = 'field field-check';
    const input = document.createElement('input');
    input.type = 'checkbox';
    input.checked = Boolean(checked);
    const text = document.createElement('span');
    text.textContent = label;
    wrap.append(input, text);
    return { wrap, input };
  }

  // Grade dropdown for the editor; keeps an unknown current code selectable so it isn't lost silently.
  function gradeField(label, value) {
    const wrap = document.createElement('label');
    wrap.className = 'field';
    const text = document.createElement('span');
    text.textContent = label;
    const input = document.createElement('select');
    fillGradeOptions(input);
    if (value && !grades.some(g => g.code === value)) {
      input.append(new Option(value, value));
    }
    input.value = value;
    wrap.append(text, input);
    return { wrap, input };
  }

  // Replaces a select's options with "선택 안 함" plus every grade.
  function fillGradeOptions(select) {
    select.replaceChildren(
      new Option('선택 안 함', ''),
      ...grades.map(g => new Option(g.label, g.code))
    );
  }

  async function loadGrades() {
    try {
      grades = await api('GET', '/users/grades');
    } catch (e) {
      grades = [];
      showError('직급 목록을 불러오지 못했습니다. ' + e.message);
    }
    const selected = gradeSelect.value;
    fillGradeOptions(gradeSelect);
    if (grades.some(g => g.code === selected)) gradeSelect.value = selected;
  }

  function stopEditing() {
    editingId = null;
    clearError();
    render();
  }

  function formatDate(value) {
    if (!value) return '';
    // "2026-12-02T10:15:30.123" -> "2026-12-02 10:15"
    return String(value).replace('T', ' ').slice(0, 16);
  }

  async function load() {
    try {
      users = await api('GET', '/users');
      fillDepartmentFilter();
      if (editingId !== null && !users.some(u => u.id === editingId)) editingId = null;
      render();
    } catch (e) {
      showError(e.message);
    }
  }

  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const body = {
      name: nameInput.value.trim(),
      email: emailInput.value.trim(),
      phone: phoneInput.value.trim(),
      grade: gradeSelect.value,
      jobTitle: jobTitleInput.value.trim(),
      admin: adminInput.checked
    };
    if (departmentSelect.value) body.departmentId = Number(departmentSelect.value);
    run(async () => {
      await api('POST', '/users', body);
      form.reset();
      await App.refresh();
    }).then((ok) => { if (ok) nameInput.focus(); });
  });

  // Every change of users or departments (here or in the header) redraws the list from App's copy.
  window.addEventListener('app:user-changed', () => {
    users = App.users().slice();
    if (editingId !== null && !users.some(u => u.id === editingId)) editingId = null;
    const selected = departmentSelect.value;
    fillDepartmentOptions(departmentSelect);
    departmentSelect.value = selected;
    fillDepartmentFilter();
    render();
  });

  // Grades first, so an editor opened right after loading already has its choices.
  loadGrades().then(() => Promise.all([App.ready, loadRoles()])).then(load);
})();
