import { useState } from 'react';
import { getReportData } from '../services/dashboardService';
import { useResource } from '../hooks/useResource';
import { formatMoney, localDate, SERVICE_LABELS, STATUS_LABELS, toCents } from '../utils/service';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';

export default function ReportsPage() {
  const { data, loading, error, retry } = useResource(getReportData);
  const [start, setStart] = useState(() => localDate().slice(0, 8) + '01');
  const [end, setEnd] = useState(localDate);
  const valid = Boolean(start && end && start <= end);
  const inRange = (date) => valid && date >= start && date <= end;
  const records = (data?.records || []).filter((item) => inRange(item.serviceDate));
  const appointments = (data?.appointments || []).filter((item) => inRange(item.appointmentDateTime.slice(0, 10)));
  const totalCents = records.reduce((sum, item) => sum + toCents(item.cost), 0);
  const metrics = [
    ['Randevu', appointments.length], ['Tamamlanan servis işlemi', records.length],
    ['Toplam işlem maliyeti', formatMoney(totalCents / 100)],
    ['Ortalama işlem maliyeti', records.length ? formatMoney(totalCents / records.length / 100) : 'Kayıt yok'],
  ];
  return <section className="page-content">
    <PageHeading title="Servis özetleri">
      <input aria-label="Başlangıç tarihi" id="report-start" type="date" value={start} onChange={(e) => setStart(e.target.value)} />
      <span>–</span>
      <input aria-label="Bitiş tarihi" id="report-end" type="date" value={end} onChange={(e) => setEnd(e.target.value)} />
    </PageHeading>
    {!valid && <p className="form-error" role="alert">Geçerli bir tarih aralığı seçin. Bitiş tarihi başlangıçtan önce olamaz.</p>}
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : valid && <>
      <dl className="totals">{metrics.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
      <div className="columns">
        <section><h2>İşlem türlerine göre</h2>
          {Object.entries(SERVICE_LABELS).map(([type, label]) => {
            const items = records.filter((item) => item.serviceType === type);
            return <div className="report-bar" key={type}>
              <div className="spread"><strong>{label}</strong>{items.length} kayıt</div>
              <progress aria-label={label} value={items.length} max={records.length || 1} />
              <small>{formatMoney(items.reduce((sum, item) => sum + toCents(item.cost), 0) / 100)}</small>
            </div>;
          })}
        </section>
        <section><h2>Randevu durumları</h2>
          {Object.entries(STATUS_LABELS).map(([status, label]) => {
            const count = appointments.filter((item) => item.status === status).length;
            return <div className="status-bar" key={status} data-status={status}>
              {label}<progress aria-label={label} max={appointments.length || 1} value={count} /><strong>{count}</strong>
            </div>;
          })}
        </section>
      </div>
      <p className="note">İki sınır günü de dahildir. Randevular planlanan güne, servis kayıtları işlemin yapıldığı güne göre sayılır.</p>
      {!records.length && !appointments.length && <p>Seçili dönemde randevu veya servis kaydı bulunmuyor.</p>}
    </>}
  </section>;
}
