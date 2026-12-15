// User management UI that talks to the /users REST API.
(function () {
  'use strict';

  const form = document.getElementById('add-form');
  const nameInput = document.getElementById('new-name');
  const emailInput = document.getElementById('new-email');
  const phoneInput = document.getElementById('new-phone');
  const gradeSelect = document.getElementById('new-grade');
  const jobTitleInput = document.getElementById('new-job-title');
  const list = document.getElementById('user-list');
  const empty = document.getElementById('empty');
  const count = document.getElementById('count');
  const errorBox = document.getElementById('error');

  let users = [];
  let grades = []; // [{code, label, rank}] from GET /users/grades, lowest first
  let editingId = null;

  // Error carrying the HTTP status so callers can react to 404.
  class ApiError extends Error {
    constructor(message, status) {
      super(message);
      this.status = status;
    }
  }

  // Calls the API and returns parsed JSON (or null for 204). Throws ApiError with the server's message.
  async function api(method, url, body) {
    const options = { method, headers: {} };
    if (body !== undefined) {
      options.headers['Content-Type'] = 'application/json';
      options.body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(url, options);
    } catch (e) {
      throw new ApiError('서버에 연결할 수 없습니다.', 0);
    }
    if (!res.ok) {
      throw new ApiError(await errorMessage(res), res.status);
    }
    return res.status === 204 ? null : res.json();
  }

  // Prefers the server's "detail" (problem details JSON); falls back to a message per status.
  async function errorMessage(res) {
    try {
      const data = await res.json();
      if (data && data.detail) return data.detail;
    } catch (e) {
      // Body was not JSON.
    }
    if (res.status === 400) return '입력값이 올바르지 않습니다.';
    if (res.status === 404) return '해당 사용자를 찾을 수 없습니다.';
    if (res.status === 409) return '이미 등록된 이메일입니다.';
    return '요청에 실패했습니다. (HTTP ' + res.status + ')';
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
    list.replaceChildren(...users.map(u => (u.id === editingId ? renderEditor(u) : renderItem(u))));
    empty.hidden = users.length > 0;
    count.hidden = users.length === 0;
    count.textContent = '총 ' + users.length + '명';
  }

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

    info.append(name, job, meta, created);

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
        users = users.filter(u => u.id !== user.id);
        render();
      });
    });

    actions.append(edit, del);
    li.append(info, actions);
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
    editor.append(nameEl.wrap, emailEl.wrap, phoneEl.wrap, gradeEl.wrap, jobTitleEl.wrap, actions);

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
      if (Object.keys(changes).length === 0) { stopEditing(); return; }

      save.disabled = true;
      run(async () => {
        const updated = await api('PATCH', '/users/' + user.id, changes);
        users = users.map(u => (u.id === updated.id ? updated : u));
        editingId = null;
        render();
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
      jobTitle: jobTitleInput.value.trim()
    };
    run(async () => {
      const created = await api('POST', '/users', body);
      users.push(created);
      render();
      form.reset();
    }).then((ok) => { if (ok) nameInput.focus(); });
  });

  // Grades first, so an editor opened right after loading already has its choices.
  loadGrades().then(load);
})();
