import { useCallback, useRef, useState } from 'react';
import { DayPicker } from '../components/Workspace';
import AsyncState from '../components/AsyncState';
import ActionButton from '../components/ActionButton';
import EntryForm from '../components/EntryForm';
import PageHeading from '../components/PageHeading';
import { useResource } from '../hooks/useResource';
import { getCalendarSlots, getCalendarStaff, publishCalendarSlots, timeRange, withdrawCalendarSlot } from '../services/calendarService';
import { staffOptions } from '../utils/account';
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
  const [day, setDay] = useState('');
  const date = day || slots?.[0]?.start.slice(0, 10) || localDate();
  const rows = (slots || []).filter((slot) => slot.start.startsWith(date)).sort((a, b) => a.start.localeCompare(b.start));
  const [notice, setNotice] = useState('');
  const [failure, setFailure] = useState('');
  const [removing, setRemoving] = useState(false);
  const inFlight = useRef(false);

  async function publish(period) {
    setNotice('');
    setFailure('');
    await publishCalendarSlots(staffId, period);
    setDay(period.day);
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
    <div className="split-layout calendar-layout">
      <EntryForm
        initialValues={{ day: '', start: '', end: '' }}
        fields={[
          { name: 'day', label: 'Tarih', type: 'date', min: localDate(), wide: true },
          { name: 'start', label: 'Başlangıç', type: 'select', options: times.slice(0, -1) },
          { name: 'end', label: 'Bitiş', type: 'select', options: times.slice(1) },
        ]}
        validate={validatePeriod}
        onSave={publish}
        submitLabel="Saatleri aç"
      >
        <h2>Randevu saatlerini aç</h2>
        <p>Her yarım saatlik dilim için bir araç kabul edilir.</p>
      </EntryForm>
      <section>
        <div className="spread"><h2>Planlanan saatler</h2><DayPicker value={date} onChange={setDay} /></div>
        {notice && <p className="success-notice" role="status">{notice}</p>}
        {failure && <p className="form-error" role="alert">{failure}</p>}
        {loading || error ? <AsyncState loading={loading} error={error} retry={retry} />
          : rows.length ? (
            <div className="table-scroll" role="region" aria-label="Planlanan randevu saatleri" tabIndex={0}>
              <table className="data-table">
                <thead><tr><th>Saat</th><th>Durum</th><th>İşlem</th></tr></thead>
                <tbody>
                  {rows.map((slot) => (
                    <tr key={slot.id}>
                      <td>{timeRange(slot)}</td>
                      <td><span className={slot.busy ? 'state' : 'state ready'}>{slot.busy ? 'Dolu' : 'Boş'}</span></td>
                      <td>{slot.busy ? '—' : (
                        <ActionButton icon="close" disabled={removing}
                          aria-label={`${formatDate(slot.start, true)} randevu saatini kapat`}
                          onClick={() => withdraw(slot.id)}>Saati kapat</ActionButton>
                      )}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <p>Bu gün için planlanan saat yok.</p>}
      </section>
    </div>
  );
}

export default function AppointmentCalendarPage({ user }) {
  const { data: team, loading, error, retry } = useResource(getCalendarStaff);
  const [selection, setSelection] = useState('');
  const staffId = selection || team?.[0]?.id.toString();

  return (
    <section className="page-content form-page">
      <PageHeading title="Randevu takvimi">
        {staffId && user.role === 'ADMIN' && <select aria-label="Kapasiteyi açan personel" id="calendar-staff"
          value={staffId} onChange={(event) => setSelection(event.target.value)}>
          {staffOptions(team).map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
        </select>}
      </PageHeading>
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> :
        staffId ? <StaffCalendar key={staffId} staffId={staffId} /> : <div className="empty-state"><h2>Aktif personel bulunamadı</h2></div>}
    </section>
  );
}
