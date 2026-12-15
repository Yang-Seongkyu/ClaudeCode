// Main page: shows short summaries on the "할 일 목록" and "사용자 관리" and "부서 관리" cards.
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
