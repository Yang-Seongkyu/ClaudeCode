// Shared by every page: the common header (menu + "현재 사용자" picker) and the API helper.
//
// A page puts <header class="app-header" data-page="users"></header> at the top of <body> and loads
// this file; the header is drawn here so the menu lives in one place.
//
// There is no login yet. The header's dropdown picks which employee you are acting as, and is
// kept in localStorage. Pages ask App.canManage() before showing admin-only controls.
// While no user is an admin yet, everyone may manage (setup mode), so the first admin can be made.
(function () {
  'use strict';

  const STORAGE_KEY = 'currentUserId';

  // Error carrying the HTTP status so callers can react to 404.
  class ApiError extends Error {
    constructor(message, status) {
      super(message);
      this.status = status;
    }
  }

  // Calls the API and returns parsed JSON (or null for 204). Throws ApiError with the server's message.
  // A failed 등록·수정·삭제 (any method but GET) also pops up the message in an alert, since a page's
  // error line can be out of view; pass { quiet: true } to show it yourself (e.g. after rewording it).
  async function api(method, url, body, { quiet = false } = {}) {
    try {
      return await request(method, url, body);
    } catch (e) {
      if (method !== 'GET' && !quiet) window.alert(e.message);
      throw e;
    }
  }

  async function request(method, url, body) {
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
    if (res.status === 404) return '대상을 찾을 수 없습니다.';
    if (res.status === 409) return '다른 데이터와 충돌합니다.';
    return '요청에 실패했습니다. (HTTP ' + res.status + ')';
  }

  const MENU = [
    { page: 'home', href: '/', label: '홈' },
    { page: 'users', href: '/users.html', label: '직원' },
    { page: 'departments', href: '/departments.html', label: '부서' },
    { page: 'projects', href: '/projects.html', label: '프로젝트' },
    { page: 'dashboard', href: '/dashboard.html', label: '투입 현황' },
    { page: 'customers', href: '/customers.html', label: '고객사' },
    { page: 'attendance', href: '/attendance.html', label: '내 근태' },
    { page: 'board', href: '/attendance-board.html', label: '근태 현황' },
    { page: 'todo', href: '/todo.html', label: '할 일' }
  ];

  // Fills the page's <header class="app-header"> with the brand, the menu and the user picker.
  function renderHeader() {
    const header = document.querySelector('header.app-header');
    if (!header || header.childElementCount > 0) return;
    const current = header.dataset.page;

    const brand = document.createElement('a');
    brand.className = 'app-brand';
    brand.href = '/';
    brand.textContent = '회색갈기SW';

    const nav = document.createElement('nav');
    nav.className = 'app-menu';
    nav.setAttribute('aria-label', '메뉴');
    MENU.forEach(item => {
      const a = document.createElement('a');
      a.href = item.href;
      a.textContent = item.label;
      if (item.page === current) a.setAttribute('aria-current', 'page');
      nav.append(a);
    });

    const who = document.createElement('div');
    who.className = 'app-user';
    const label = document.createElement('label');
    label.htmlFor = 'current-user';
    label.textContent = '현재 사용자';
    const select = document.createElement('select');
    select.id = 'current-user';
    const role = document.createElement('span');
    role.id = 'current-role';
    role.className = 'app-role';
    who.append(label, select, role);

    header.append(brand, nav, who);
  }

  let users = [];
  let departments = [];
  let loadFailed = false; // true when the last load of users or departments failed

  function currentUser() {
    const id = Number(localStorage.getItem(STORAGE_KEY));
    return users.find(u => u.id === id) || null;
  }

  // No admin yet. Never true after a failed load: empty lists then mean "unknown", not "no admin".
  function setupMode() {
    return !loadFailed && !users.some(u => u.admin);
  }

  // 관리자, or anyone while no admin exists yet.
  function canManage() {
    const me = currentUser();
    return setupMode() || Boolean(me && me.admin);
  }

  // Short role text for a user: "관리자", "개발1팀 팀장", or "" for neither.
  function roleOf(user) {
    if (!user) return '';
    const roles = [];
    if (user.admin) roles.push('관리자');
    departments.filter(d => d.leaderId === user.id).forEach(d => roles.push(d.name + ' 팀장'));
    return roles.join(' · ');
  }

  function renderPicker() {
    const select = document.getElementById('current-user');
    const role = document.getElementById('current-role');
    if (!select) return;
    const me = currentUser();
    select.replaceChildren(
      new Option('선택 안 함', ''),
      ...users.map(u => new Option(u.name + (u.gradeLabel ? ' ' + u.gradeLabel : ''), String(u.id)))
    );
    select.value = me ? String(me.id) : '';
    if (role) {
      if (loadFailed) {
        role.textContent = '직원·부서 목록을 불러오지 못해 관리 기능을 껐어요';
      } else if (setupMode()) {
        role.textContent = '관리자가 없어 누구나 관리할 수 있어요';
      } else {
        role.textContent = me ? (roleOf(me) || '직원') : '누구로 볼지 골라 주세요';
      }
    }
  }

  // Reloads users and departments, redraws the picker and tells the page.
  async function refresh() {
    try {
      [users, departments] = await Promise.all([api('GET', '/users'), api('GET', '/departments')]);
      loadFailed = false;
    } catch (e) {
      users = [];
      departments = [];
      loadFailed = true;
    }
    renderPicker();
    window.dispatchEvent(new CustomEvent('app:user-changed', { detail: { user: currentUser() } }));
  }

  function init() {
    renderHeader();
    const select = document.getElementById('current-user');
    if (select) {
      select.addEventListener('change', () => {
        if (select.value) localStorage.setItem(STORAGE_KEY, select.value);
        else localStorage.removeItem(STORAGE_KEY);
        renderPicker();
        window.dispatchEvent(new CustomEvent('app:user-changed', { detail: { user: currentUser() } }));
      });
    }
    return refresh();
  }

  // Resolves once the header is drawn and users/departments are loaded.
  const ready = new Promise(resolve => {
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', () => init().then(resolve));
    else init().then(resolve);
  });

  window.App = {
    ApiError, api, ready, refresh, currentUser, canManage, setupMode, roleOf,
    loadFailed: () => loadFailed,
    users: () => users,
    departments: () => departments
  };
})();
