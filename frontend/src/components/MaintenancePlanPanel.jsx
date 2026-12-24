import { useCallback } from 'react';
import ActionButton from './ActionButton';
import Icon from './Icon';
import { useResource } from '../hooks/useResource';
import { getVehicleMaintenancePlan } from '../services/vehicleService';
import { displayDay } from '../utils/appointment';
import { formatNumber } from '../utils/vehicle';
import './maintenance-summary.css';

const labels = {
  APPROACHING: ['Yaklaşıyor', 'Bakım yaklaşıyor'],
  DUE: ['Zamanı geldi', 'Bakım zamanı geldi'],
  OVERDUE: ['Gecikti', 'Bakım gecikti'],
};

function remaining(value, isDate) {
  if (value === 0) return isDate ? 'Bugün' : 'Sınıra ulaşıldı';
  const amount = formatNumber(Math.abs(value)) + (isDate ? ' gün' : ' km');
  if (value > 0) return amount + ' kaldı';
  return amount + (isDate ? ' geçti' : ' aşıldı');
}

function Limit({ icon, value, amount, reached }) {
  const isDate = icon === 'calendar';
  return <div className="service-limit" data-reached={amount <= 0}>
    <Icon name={icon} size={20} />
    <div>
      <strong>{value}</strong>
      {(!reached || amount <= 0) && <span>{remaining(amount, isDate)}</span>}
    </div>
  </div>;
}

export default function MaintenancePlanPanel({ vehicleId, scope, compact = false }) {
  const loader = useCallback(
    (signal) => getVehicleMaintenancePlan(vehicleId, scope, signal),
    [vehicleId, scope],
  );
  const { data, loading, error, retry } = useResource(loader);
  if (loading) return <p role="status">Bakım planı yükleniyor…</p>;
  if (error) return <div role="alert">Bakım planı yüklenemedi. <ActionButton icon="refresh" onClick={retry}>Tekrar dene</ActionButton></div>;

  const plan = data?.schedule;
  const label = labels[plan?.status]?.[compact ? 1 : 0];
  const badge = label ? <span className="maintenance-status" data-status={plan.status}>{label}</span> : null;
  if (compact) return plan ? badge : <small>Henüz bakım kaydı yok</small>;
  const reached = plan && (plan.daysUntilMaintenance <= 0 || plan.kilometersUntilMaintenance <= 0);
  return <section className="maintenance service-summary" aria-label="Periyodik bakım">
    <div className="spread"><h2>Sonraki bakım</h2>{badge}</div>
    {plan ? <>
      <div className="service-limits">
        <Limit icon="calendar" value={displayDay(plan.nextMaintenanceDate)}
          amount={plan.daysUntilMaintenance} reached={reached} />
        <span>veya</span>
        <Limit icon="gauge" value={formatNumber(plan.nextMaintenanceMileage) + ' km'}
          amount={plan.kilometersUntilMaintenance} reached={reached} />
      </div>
      <dl className="previous-service">
        <dt>Son bakım</dt>
        <dd>{displayDay(plan.lastMaintenanceDate)} · {formatNumber(plan.lastMaintenanceMileage)} km</dd>
      </dl>
    </> : <p>Henüz periyodik bakım kaydı yok.</p>}
  </section>;
}
