import { Tabs } from '../components/Workspace';
import Icon from '../components/Icon';
import { useEffect, useState } from 'react';
import { getDashboardData } from '../services/dashboardService';
import { useResource } from '../hooks/useResource';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';
import AppointmentGroups from '../components/AppointmentGroups';

const views = { upcoming: 'Yaklaşan randevular', today: 'Bugün', unassigned: 'Personel atanmamış' };

export default function AdminHomePage() {
  const { data, loading, error, retry } = useResource(getDashboardData);
  const [view, setView] = useState('upcoming');
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 60000);
    return () => window.clearInterval(timer);
  }, []);
  const active = (data?.appointments || []).filter((item) => ['PENDING', 'CONFIRMED'].includes(item.status));
  const today = active.filter((item) => new Date(item.appointmentDateTime).toDateString() === now.toDateString());
  const unassigned = active.filter((item) => item.status !== 'PENDING' && item.assignedStaffId == null);
  const upcoming = active.filter((item) => new Date(item.appointmentDateTime) >= now);
  const sorted = [...({ upcoming, today, unassigned }[view])].sort((a, b) => new Date(a.appointmentDateTime) - new Date(b.appointmentDateTime));
  const appointmentSummary = [
    ['Aktif araç', data?.vehicles.length, 'car'],
    ['Bugünkü aktif randevu', today.length, 'calendar'],
    ['Onay bekleyen', active.filter((item) => item.status === 'PENDING').length, 'clock', 'summary-pending'],
    ['Personel atanmamış', unassigned.length, 'users'],
  ];

  return <section className="page-content">
    <PageHeading title="Genel bakış">
      <Icon name="calendar" size={18} />{now.toLocaleDateString('tr-TR', { dateStyle: 'full' })}
    </PageHeading>
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : data && <div className="day-overview">
      <dl className="metrics" aria-label="Servis özeti">
        {appointmentSummary.map(([label, count, icon, className]) => <div key={label} className={className}>
          <dt><Icon name={icon} size={25} />{label}</dt><dd>{count}</dd>
        </div>)}
      </dl>
      <div>
        <h2>Randevu akışı</h2>
        <Tabs options={Object.entries(views)} value={view} onChange={setView} label="Randevu görünümü" />
        {sorted.length ? <AppointmentGroups rows={sorted.slice(0, 8)} /> : <p>Bu görünümde aktif randevu bulunmuyor.</p>}
        {sorted.length > 8 && <small>İlk 8 randevu gösteriliyor.</small>}
      </div>
    </div>}
  </section>;
}
