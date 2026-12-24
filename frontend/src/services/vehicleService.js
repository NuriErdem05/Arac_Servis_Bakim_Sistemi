import { apiRequest } from './apiClient';
import { getSession } from './authSession';

function getOwnerId() {
  const ownerId = getSession().user?.id;
  if (!Number.isSafeInteger(ownerId) || ownerId <= 0) {
    throw new Error('Kullanıcı oturumu bulunamadı. Lütfen tekrar giriş yapın.');
  }
  return ownerId;
}

function vehiclePath(id) {
  const number = Number(id);
  if (!Number.isSafeInteger(number) || number <= 0) {
    throw new Error('Geçersiz araç numarası.');
  }
  return `/vehicles/${number}`;
}

export function getVehicles(signal) {
  return loadVehicles('/vehicles', signal);
}

export function getStaffCatalog(signal) {
  return loadVehicles('/vehicles/service/catalog', signal);
}

async function loadVehicles(path, signal) {
  const data = await apiRequest(path, { signal });
  if (!Array.isArray(data)) throw new Error('Araç listesi beklenen biçimde alınamadı.');
  return data;
}

export function getStaffCatalogVehicle(id, signal) {
  return loadVehicle(id, signal, true);
}

export function getVehicle(id, signal) {
  return loadVehicle(id, signal, false);
}

async function loadVehicle(id, signal, catalog) {
  const path = vehiclePath(id);
  const data = await apiRequest(catalog ? '/vehicles/service/catalog/' + Number(id) : path, { signal });
  if (!data || typeof data !== 'object' || data.id !== Number(id)) {
    throw new Error('Araç bilgileri beklenen biçimde alınamadı.');
  }
  return data;
}

export async function getVehicleOwners(signal) {
  const data = await apiRequest('/vehicles/owners', { signal });
  if (!Array.isArray(data)) throw new Error('Araç sahipleri alınamadı.');
  return data;
}

export function lookupServiceVehicle(plate) {
  return apiRequest('/vehicles/service/lookup?' + new URLSearchParams({ plate }));
}

export function createVehicle(vehicle, ownerId = getOwnerId()) {
  return apiRequest('/vehicles', {
    method: 'POST',
    body: { ...vehicle, ownerId },
  });
}

export function updateVehicle(id, vehicle) {
  return apiRequest(`${vehiclePath(id)}?ownerId=${getOwnerId()}`, {
    method: 'PUT',
    body: vehicle,
  });
}

export function updateServiceVehicle(id, vehicle) {
  vehiclePath(id);
  return apiRequest(`/vehicles/service/${Number(id)}`, { method: 'PUT', body: vehicle });
}

export function getVehicleMaintenancePlan(id, scope, signal) {
  const path = vehiclePath(id);
  const endpoint = scope === 'service'
    ? `/vehicles/service/${Number(id)}/maintenance-plan`
    : `${path}/maintenance-plan?ownerId=${getOwnerId()}`;
  return apiRequest(endpoint, { signal });
}

export function updateMileage(id, currentMileage) {
  return apiRequest(vehiclePath(id) + '/mileage', { method: 'PUT', body: { currentMileage } });
}

export function deleteVehicle(id) {
  return apiRequest(vehiclePath(id), { method: 'DELETE' });
}
