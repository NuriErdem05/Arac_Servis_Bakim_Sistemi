import { apiRequest } from './apiClient';

const calendarPath = '/appointment-calendar';

export function getAvailableSlots(signal) {
  return apiRequest(calendarPath + '/available', { signal });
}

export function getCalendarStaff(signal) {
  return apiRequest(calendarPath + '/staff', { signal });
}

export function getCalendarSlots(staffId, signal) {
  return apiRequest(`${calendarPath}/staff/${staffId}/slots`, { signal });
}

export function publishCalendarSlots(staffId, period) {
  return apiRequest(`${calendarPath}/staff/${staffId}/slots`, { method: 'POST', body: period });
}

export function withdrawCalendarSlot(staffId, slotId) {
  return apiRequest(`${calendarPath}/staff/${staffId}/slots/${slotId}`, { method: 'DELETE' });
}

export function timeRange(slot) {
  return `${slot.start.slice(11, 16)}–${slot.end.slice(11, 16)}`;
}
