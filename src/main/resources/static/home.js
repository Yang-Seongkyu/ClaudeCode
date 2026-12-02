// Main page: shows a short summary of todos on the "할 일 목록" card.
(function () {
  'use strict';

  const summary = document.getElementById('todo-summary');

  fetch('/todos')
    .then(function (res) {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.json();
    })
    .then(function (todos) {
      if (todos.length === 0) {
        summary.textContent = '아직 할 일이 없어요. 첫 할 일을 추가해 보세요.';
        return;
      }
      const remaining = todos.filter(function (t) { return !t.done; }).length;
      summary.textContent = '전체 ' + todos.length + '개 중 ' + remaining + '개 남았어요.';
    })
    .catch(function () {
      // Keep the default description if the API is unavailable.
    });
})();
