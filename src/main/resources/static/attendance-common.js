// Small helpers shared by the two attendance pages (내 근태, 근태 현황).
window.Attendance = {
  WEEKDAYS: ['일', '월', '화', '수', '목', '금', '토'],

  // "2027-01-13" -> "1/13 (수)"
  dateLabel(date) {
    if (!date) return '';
    const [y, m, d] = date.split('-').map(Number);
    const dow = new Date(y, m - 1, d).getDay();
    return m + '/' + d + ' (' + this.WEEKDAYS[dow] + ')';
  },

  // "08:55:00" -> "08:55"
  hm(time) {
    return time ? String(time).slice(0, 5) : '';
  },

  badgeClass(status) {
    return status ? 'badge-a-' + status.toLowerCase().replace(/_/g, '-') : '';
  },

  // This month as "2027-01" in the browser's time.
  thisMonth() {
    const now = new Date();
    return now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0');
  }
};
