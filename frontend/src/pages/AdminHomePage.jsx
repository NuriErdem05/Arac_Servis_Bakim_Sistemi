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
  const unassigned = active.filter((item) => item.assignedStaffId == null);
  const upcoming = active.filter((item) => new Date(item.appointmentDateTime) >= now);
  const sorted = [...({ upcoming, today, unassigned }[view])].sort((a, b) => new Date(a.appointmentDateTime) - new Date(b.appointmentDateTime));
  const appointmentSummary = [
    ['Bugünkü aktif randevu', today.length, 'calendar'],
    ['Onay bekleyen', active.filter((item) => item.status === 'PENDING').length, 'clock', 'summary-pending'],
    ['Personel atanmamış', unassigned.length, 'users'],
  ];

  return <section className="page-content dashboard">
    <PageHeading title="Genel bakış" eyebrow="">
      <a className="button button-primary" href="#/appointments/new"><Icon name="plus" size={17} />Randevu oluştur</a>
      <a className="button button-secondary" href="#/service-records/new">Servis kaydı oluştur</a>
    </PageHeading>
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : data && <>
      <section className="dashboard-summary" aria-label="Servis özeti">
        <dl className="summary-vehicles">
          <div>
            <dt><Icon name="car" size={16} />Aktif araç</dt>
            <dd>{data.vehicles.length}</dd>
          </div>
        </dl>
        <dl className="summary-appointments">
          {appointmentSummary.map(([label, count, icon, className]) => (
            <div key={label} className={className}>
              <dt><Icon name={icon} size={16} />{label}</dt>
              <dd>{count}</dd>
            </div>
          ))}
        </dl>
      </section>
      <div className="overview-heading dashboard-flow-heading">
        <div>
          <h2>Randevu akışı</h2>
          <p>{now.toLocaleDateString('tr-TR', { dateStyle: 'long' })}</p>
        </div>
        <a href="#/appointments">Randevuları görüntüle<Icon name="arrow" size={16} /></a>
      </div>
      <div className="overview-filters" role="group" aria-label="Randevu görünümü">{Object.entries(views).map(([key, label]) => <button key={key} type="button" aria-pressed={view === key} onClick={() => setView(key)}>{label}</button>)}</div>
      <p className="overview-count" aria-live="polite">{sorted.length} randevu{sorted.length > 8 && ' · İlk 8 kayıt gösteriliyor'}</p>
      {sorted.length ? <AppointmentGroups rows={sorted.slice(0, 8)} heading="h3" /> : <p className="dashboard-empty">Bu görünümde aktif randevu bulunmuyor.</p>}
    </>}
  </section>;
}
