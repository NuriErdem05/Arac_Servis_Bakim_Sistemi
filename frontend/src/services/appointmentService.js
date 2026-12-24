import { apiRequest } from './apiClient';
import { positiveId } from '../utils/appointment';

export async function getAppointments(signal) {
  const data = await apiRequest('/appointments/service', { signal });
  if (!Array.isArray(data)) throw new Error('Randevu listesi beklenen biçimde alınamadı.');
  return data;
}

export async function getAssignedVehicleIds(staffId, signal) {
  const data = await apiRequest('/appointments/assigned?staffId=' + staffId, { signal });
  if (!Array.isArray(data)) throw new Error('Atanan randevular alınamadı.');
  return new Set(data
    .filter((item) => item.assignedStaffId === staffId && ['CONFIRMED', 'COMPLETED'].includes(item.status))
    .map((item) => item.vehicleId));
}

export async function getScopedAppointments(user, signal) {
  if (user.role !== 'USER') return getAppointments(signal);

  const path = `/appointments?ownerId=${user.id}`;
  const data = await apiRequest(path, { signal });
  if (!Array.isArray(data)) throw new Error('Randevu listesi beklenen biçimde alınamadı.');
  return data;
}

export async function getAppointment(id, user, signal) {
  if (!positiveId(id)) throw new Error('Geçersiz randevu numarası.');
  const path = user.role === 'USER'
    ? `/appointments/${Number(id)}?ownerId=${user.id}`
    : `/appointments/service/${Number(id)}`;
  const data = await apiRequest(path, { signal });
  if (!data || data.id == null) throw new Error('Randevu bilgisi alınamadı.');
  return data;
}
export function createAppointment(body) { return apiRequest('/appointments', { method: 'POST', body }); }
export function assignStaff(id, staffId) { return apiRequest(`/appointments/${Number(id)}/staff`, { method: 'PUT', body: { staffId: Number(staffId) } }); }
export function getAssignableStaff(id, signal) {
  return apiRequest(`/appointments/service/${Number(id)}/assignable-staff`, { signal });
}
export function updateStatus(id, status, staffId) {
  const body = staffId == null ? { status } : { status, staffId: Number(staffId) };
  return apiRequest(`/appointments/${Number(id)}/status`, { method: 'PUT', body });
}

export function rescheduleAppointment(id, appointmentDateTime) {
  return apiRequest(`/appointments/${Number(id)}/time`, { method: 'PUT', body: { appointmentDateTime } });
}

export function deleteAppointment(id) {
  if (!positiveId(id)) throw new Error('Geçersiz randevu numarası.');
  return apiRequest('/appointments/' + Number(id), { method: 'DELETE' });
}
