import ActionButton from './ActionButton';
import { useCallback } from 'react';
import { useResource } from '../hooks/useResource';
import { getVehicleMaintenancePlan } from '../services/vehicleService';
import { Facts } from './Workspace';
import { displayDay } from '../utils/appointment';
import { formatNumber } from '../utils/vehicle';

const statusLabels = {
  ON_TRACK: 'Bakım planı normal',
  APPROACHING: 'Bakım yaklaşıyor',
  DUE: 'Bakım zamanı geldi',
  OVERDUE: 'Bakım gecikti',
};

function formatDays(days) {
  if (days < 0) return `${formatNumber(-days)} gün geçti`;
  if (days === 0) return 'Bakım tarihi bugün';
  return `${formatNumber(days)} gün kaldı`;
}

function formatKilometers(kilometers) {
  if (kilometers < 0) return `${formatNumber(-kilometers)} km aşıldı`;
  if (kilometers === 0) return 'Bakım kilometresine ulaşıldı';
  return `${formatNumber(kilometers)} km kaldı`;
}

export default function MaintenancePlanPanel({ vehicleId, scope, compact = false }) {
  const loader = useCallback(
    (signal) => getVehicleMaintenancePlan(vehicleId, scope, signal),
    [vehicleId, scope],
  );
  const { data: plan, loading, error, retry } = useResource(loader);
  const schedule = plan?.schedule;

  const badge = schedule && <span className="maintenance-status" data-status={schedule.status}>
    {statusLabels[schedule.status] || 'Bakım durumu belirlenemedi'}
  </span>;
  if (loading) return <p role="status">Bakım planı yükleniyor…</p>;
  if (error) return <div role="alert">Bakım planı yüklenemedi. <ActionButton icon="refresh" onClick={retry}>Tekrar dene</ActionButton></div>;
  if (compact) return badge || <small>Henüz bakım kaydı yok</small>;
  if (!plan) return null;
  return <section className="maintenance">
    <div className="spread"><h2>Periyodik bakım</h2>{badge}</div>
    {schedule ? <>
      <Facts rows={[['Son bakım', displayDay(schedule.lastMaintenanceDate) + ' · ' + formatNumber(schedule.lastMaintenanceMileage) + ' km']]} />
      <div className="next-service">
        <div>Sonraki bakım tarihi<strong>{displayDay(schedule.nextMaintenanceDate)}</strong>{formatDays(schedule.daysUntilMaintenance)}</div>
        <div>Sonraki bakım kilometresi<strong>{formatNumber(schedule.nextMaintenanceMileage)} km</strong>{formatKilometers(schedule.kilometersUntilMaintenance)}</div>
      </div>
      <progress aria-label="Bakım kilometre aralığında kat edilen mesafe" max={plan.intervalKilometers}
        value={Math.max(0, plan.intervalKilometers - schedule.kilometersUntilMaintenance)} />
    </> : <p>Bakım planı için bu araca bir periyodik bakım kaydı eklenmeli.</p>}
    <p>{formatNumber(plan.intervalMonths)} ay veya {formatNumber(plan.intervalKilometers)} km, hangisi önce dolarsa.
      {schedule && ` Hatırlatma, bakıma ${formatNumber(plan.reminderDays)} gün veya ${formatNumber(plan.reminderKilometers)} km kaldığında başlar.`}</p>
  </section>;
}
