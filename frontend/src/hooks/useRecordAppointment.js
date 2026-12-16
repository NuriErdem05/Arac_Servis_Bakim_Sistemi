import { useCallback } from 'react';
import { getAppointment } from '../services/appointmentService';
import { getSession } from '../services/authSession';
import { displayDay } from '../utils/appointment';
import { useResource } from './useResource';

export function useRecordAppointment(record) {
  const appointmentId = record?.appointmentId;
  const { user } = getSession();
  const load = useCallback((signal) => {
    if (!appointmentId || !user) return null;
    return getAppointment(appointmentId, user, signal);
  }, [appointmentId, user]);
  const { data, error } = useResource(load);

  if (!appointmentId) return { label: 'Geliş şekli', value: 'Randevusuz işlem' };
  const date = data?.appointmentDateTime;
  if (error || data?.id !== appointmentId || data.vehicleId !== record.vehicleId
    || !date || !Number.isFinite(Date.parse(date)) || date.length < 16) {
    return { label: 'Geliş şekli', value: 'Randevulu işlem' };
  }
  return { label: 'Randevu zamanı', value: displayDay(date) + ' · ' + date.slice(11, 16) };
}
