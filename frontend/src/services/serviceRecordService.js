import { apiRequest } from './apiClient';
import { positiveId } from '../utils/service';

async function getList(path, signal) {
  const data = await apiRequest(path, { signal });
  if (!Array.isArray(data)) throw new Error('Servis kayıtları beklenen biçimde alınamadı.');
  return data;
}
export function getServiceRecords(signal) { return getList('/service-records/service', signal); }
export function getVehicleHistory(id, signal) {
  if (!positiveId(id)) throw new Error('Geçersiz araç numarası.');
  return getList(`/vehicles/${Number(id)}/service-records/service`, signal);
}
export function getOwnerVehicleHistory(id, ownerId, signal) {
  if (!positiveId(id) || !positiveId(ownerId)) throw new Error('Araç veya kullanıcı bilgisi geçersiz.');
  return getList(`/vehicles/${Number(id)}/service-records?ownerId=${Number(ownerId)}`, signal);
}
export function getStaffVehicleHistory(id, staffId, signal) {
  if (!positiveId(id) || !positiveId(staffId)) throw new Error('Araç veya personel bilgisi geçersiz.');
  return getList(`/vehicles/${Number(id)}/service-records/assigned?staffId=${Number(staffId)}`, signal);
}
export function getServiceRecord(id, signal) {
  return apiRequest(`/service-records/service/${Number(id)}`, { signal });
}
export function updateServiceRecord(id, body) {
  return apiRequest(`/service-records/service/${Number(id)}`, { method: 'PUT', body });
}
export function createServiceRecord(body, isStaff) {
  const path = isStaff ? '/service-records' : '/service-records/service';
  return apiRequest(path, { method: 'POST', body });
}

export function deleteServiceRecord(id) {
  if (!positiveId(id)) throw new Error('Geçersiz servis kaydı numarası.');
  return apiRequest('/service-records/service/' + Number(id), { method: 'DELETE' });
}
