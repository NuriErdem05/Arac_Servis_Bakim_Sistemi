import { getVehicles } from './vehicleService';
import { getAppointments } from './appointmentService';
import { getServiceRecords } from './serviceRecordService';

export async function getDashboardData(signal) {
  const [vehicles, appointments] = await Promise.all([
    getVehicles(signal),
    getAppointments(signal),
  ]);
  return { vehicles, appointments };
}

export async function getReportData(signal) {
  const [appointments, records] = await Promise.all([getAppointments(signal), getServiceRecords(signal)]);
  return { appointments, records };
}
