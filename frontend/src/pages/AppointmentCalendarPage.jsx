import { useCallback, useRef, useState } from 'react';
import AsyncState from '../components/AsyncState';
import EntryForm from '../components/EntryForm';
import PageHeading from '../components/PageHeading';
import { useResource } from '../hooks/useResource';
import { getCalendarSlots, getCalendarStaff, publishCalendarSlots, timeRange, withdrawCalendarSlot } from '../services/calendarService';
import { accountLabel } from '../utils/account';
import { formatDate, localDate } from '../utils/appointment';

const times = Array.from({ length: 19 }, (_, index) => {
  const hour = String(9 + Math.floor(index / 2)).padStart(2, '0');
  const value = `${hour}:${index % 2 === 0 ? '00' : '30'}`;
  return { value, label: value };
});

function validatePeriod({ day, start, end }) {
  const errors = {};
  if (!day || day < localDate()) errors.day = 'Bugünü veya gelecekte bir tarih seçin.';
  if (!start) errors.start = 'Başlangıç saatini seçin.';
  else if (day && new Date(`${day}T${start}`) <= new Date()) errors.start = 'Gelecekte bir başlangıç saati seçin.';
  if (!end || end <= start) errors.end = 'Başlangıçtan sonraki bir bitiş saatini seçin.';
  return errors;
}

function StaffCalendar({ staffId }) {
  const loadSlots = useCallback((signal) => getCalendarSlots(staffId, signal), [staffId]);
  const { data: slots, loading, error, retry } = useResource(loadSlots);
  const [notice, setNotice] = useState('');
  const [failure, setFailure] = useState('');
  const [removing, setRemoving] = useState(false);
  const inFlight = useRef(false);

  async function publish(period) {
    setNotice('');
    setFailure('');
    await publishCalendarSlots(staffId, period);
    setNotice('Randevu saatleri açıldı.');
    retry();
  }

  async function withdraw(slotId) {
    if (inFlight.current) return;
    inFlight.current = true;
    setRemoving(true);
    setNotice('');
    setFailure('');
    try {
      await withdrawCalendarSlot(staffId, slotId);
      setNotice('Randevu saati kapatıldı.');
    } catch (reason) {
      setFailure(reason.message);
    } finally {
      retry();
      inFlight.current = false;
      setRemoving(false);
    }
  }

  return (
    <>
      <EntryForm
        initialValues={{ day: '', start: '', end: '' }}
        fields={[
          { name: 'day', label: 'Tarih', type: 'date', min: localDate(), wide: true },
          { name: 'start', label: 'Başlangıç', type: 'select', options: times.slice(0, -1) },
          { name: 'end', label: 'Bitiş', type: 'select', options: times.slice(1) },
        ]}
        validate={validatePeriod}
        onSave={publish}
        cancelHref="#/appointments"
        submitLabel="Saatleri aç"
      >
        <h2>Randevu saatlerini aç</h2>
        <p>Seçtiğin aralık 30 dakikalık randevulara ayrılır. Mola için sabah ve öğleden sonra saatlerini ayrı açabilirsin.</p>
      </EntryForm>
      <section className="detail-panel">
        <h2>Planlanan saatler</h2>
        {notice && <p className="success-notice" role="status">{notice}</p>}
        {failure && <p className="form-error" role="alert">{failure}</p>}
        {loading || error ? <AsyncState loading={loading} error={error} retry={retry} />
          : slots.length ? (
            <div className="table-scroll" role="region" aria-label="Planlanan randevu saatleri" tabIndex={0}>
              <table className="data-table">
                <thead><tr><th>Tarih</th><th>Saat</th><th>Durum</th><th>İşlem</th></tr></thead>
                <tbody>
                  {slots.map((slot) => (
                    <tr key={slot.id}>
                      <td>{formatDate(slot.start.slice(0, 10))}</td>
                      <td>{timeRange(slot)}</td>
                      <td>{slot.busy ? 'Dolu' : 'Boş'}</td>
                      <td>{slot.busy ? '—' : (
                        <button
                          type="button"
                          className="button button-secondary"
                          disabled={removing}
                          aria-label={`${formatDate(slot.start, true)} randevu saatini kapat`}
                          onClick={() => withdraw(slot.id)}
                        >Saati kapat</button>
                      )}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <p>Bu personelin açık randevu saati yok.</p>}
      </section>
    </>
  );
}

export default function AppointmentCalendarPage({ user }) {
  const { data: team, loading, error, retry } = useResource(getCalendarStaff);
  const [selection, setSelection] = useState('');
  const staffId = selection || team?.[0]?.id.toString();

  return (
    <section className="page-content form-page">
      <PageHeading title="Randevu takvimi" description="Randevu alınabilecek günleri ve saatleri belirleyin." />
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} />
        : staffId ? (
          <>
            {user.role === 'ADMIN' && (
              <div className="detail-panel form-field">
                <label htmlFor="calendar-staff">Personel</label>
                <select id="calendar-staff" value={staffId} onChange={(event) => setSelection(event.target.value)}>
                  {team.map((staff) => <option key={staff.id} value={staff.id}>{accountLabel(staff.name, staff.accountNumber)}</option>)}
                </select>
              </div>
            )}
            <StaffCalendar key={staffId} staffId={staffId} />
          </>
        ) : <div className="empty-state"><h2>Aktif personel bulunamadı</h2></div>}
    </section>
  );
}
