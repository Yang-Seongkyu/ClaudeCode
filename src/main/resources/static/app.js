// Simple todo UI that talks to the /todos REST API.
(function () {
  'use strict';

  const form = document.getElementById('add-form');
  const input = document.getElementById('new-title');
  const list = document.getElementById('todo-list');
  const empty = document.getElementById('empty');
  const errorBox = document.getElementById('error');

  let todos = [];

  // Calls the API and returns parsed JSON (or null for 204). Throws Error with a Korean message on failure.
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
      if (method !== 'GET') window.alert('서버에 연결할 수 없습니다.');
      throw new Error('서버에 연결할 수 없습니다.');
    }
    if (!res.ok) {
      const message = errorMessage(res.status);
      if (method !== 'GET') window.alert(message); // 등록·수정·삭제 failures pop up, as in common.js
      throw new Error(message);
    }
    return res.status === 204 ? null : res.json();
  }

  function errorMessage(status) {
    if (status === 400) return '입력값이 올바르지 않습니다. 제목은 1~200자로 입력해 주세요.';
    if (status === 404) return '해당 할 일을 찾을 수 없습니다. 목록을 새로고침합니다.';
    return '요청에 실패했습니다. (HTTP ' + status + ')';
  }

  function showError(message) {
    errorBox.textContent = message;
    errorBox.hidden = false;
  }

  function clearError() {
    errorBox.hidden = true;
    errorBox.textContent = '';
  }

  // Runs an API action; shows errors and reloads the list on 404.
  async function run(action) {
    try {
      await action();
      clearError();
    } catch (e) {
      showError(e.message);
      if (e.message === errorMessage(404)) load();
    }
  }

  function render() {
    list.replaceChildren(...todos.map(renderItem));
    empty.hidden = todos.length > 0;
  }

  function renderItem(todo) {
    const li = document.createElement('li');
    li.className = 'todo-item' + (todo.done ? ' done' : '');
    li.dataset.id = todo.id;

    const checkbox = document.createElement('input');
    checkbox.type = 'checkbox';
    checkbox.checked = todo.done;
    checkbox.setAttribute('aria-label', '완료 표시');
    checkbox.addEventListener('change', () => run(async () => {
      const updated = await api('PATCH', '/todos/' + todo.id, { done: checkbox.checked });
      replaceTodo(updated);
    }).then(() => { checkbox.checked = currentDone(todo.id, checkbox.checked); }));

    const title = document.createElement('span');
    title.className = 'todo-title';
    title.textContent = todo.title;
    title.title = '더블클릭하여 수정';
    title.addEventListener('dblclick', () => startEdit(li, title, todo));

    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'delete-btn';
    del.textContent = '삭제';
    del.addEventListener('click', () => run(async () => {
      await api('DELETE', '/todos/' + todo.id);
      todos = todos.filter(t => t.id !== todo.id);
      render();
    }));

    li.append(checkbox, title, del);
    return li;
  }

  function currentDone(id, fallback) {
    const t = todos.find(x => x.id === id);
    return t ? t.done : fallback;
  }

  function replaceTodo(updated) {
    todos = todos.map(t => (t.id === updated.id ? updated : t));
    render();
  }

  function startEdit(li, titleEl, todo) {
    const editor = document.createElement('input');
    editor.type = 'text';
    editor.className = 'edit-input';
    editor.maxLength = 200;
    editor.value = todo.title;
    editor.setAttribute('aria-label', '할 일 제목 수정');

    let finished = false;
    const cancel = () => {
      if (finished) return;
      finished = true;
      render();
    };
    const save = () => {
      if (finished) return;
      const newTitle = editor.value.trim();
      if (newTitle === todo.title) { cancel(); return; }
      finished = true;
      run(async () => {
        const updated = await api('PATCH', '/todos/' + todo.id, { title: newTitle });
        replaceTodo(updated);
      }).then(() => {
        // On error keep the old title visible.
        if (!errorBox.hidden) render();
      });
    };

    editor.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') { e.preventDefault(); save(); }
      else if (e.key === 'Escape') { e.preventDefault(); cancel(); }
    });
    editor.addEventListener('blur', cancel);

    li.replaceChild(editor, titleEl);
    editor.focus();
    editor.select();
  }

  async function load() {
    try {
      todos = await api('GET', '/todos');
      render();
    } catch (e) {
      showError(e.message);
    }
  }

  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const title = input.value.trim();
    run(async () => {
      const created = await api('POST', '/todos', { title });
      todos.push(created);
      render();
      input.value = '';
    }).then(() => input.focus());
  });

  load();
})();
