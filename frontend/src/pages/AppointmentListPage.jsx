import { useCallback, useState } from 'react';
import { getScopedAppointments } from '../services/appointmentService';
import { useResource } from '../hooks/useResource';
import { displayDay, localDate, STATUS_LABELS } from '../utils/appointment';
import { formatPlate, normalizePlate } from '../utils/vehicle';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';
import ActionButton from '../components/ActionButton';
import StatusBadge from '../components/StatusBadge';
import { DayPicker, ListRow, SearchBox } from '../components/Workspace';
import { AppointmentPanel } from './AppointmentDetailPage';

export default function AppointmentListPage({ user }) {
  const load = useCallback((signal) => getScopedAppointments(user, signal), [user]);
  const { data, loading, error, retry } = useResource(load);
  const [status, setStatus] = useState('');
  const [search, setSearch] = useState('');
  const [day, setDay] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [conflict, setConflict] = useState('');
  const [notice, setNotice] = useState('');
  const today = localDate();
  const entries = [...(data || [])].sort((a, b) => a.appointmentDateTime.localeCompare(b.appointmentDateTime) || a.id - b.id);
  const first = entries.find((item) => item.appointmentDateTime >= today) || entries.at(-1);
  const date = day ?? first?.appointmentDateTime.slice(0, 10) ?? today;
  const rows = entries.filter((item) => {
    if (!item.appointmentDateTime.startsWith(date) || !normalizePlate(item.plate).includes(normalizePlate(search))) return false;
    if (status === 'mine') return item.assignedStaffId === user.id;
    if (status === 'unassigned') return item.status === 'CONFIRMED' && !item.assignedStaffId;
    return !status || item.status === status;
  });
  const selected = rows.find((item) => item.id === selectedId) || rows.find((item) => item.status === 'PENDING') || rows[0];

  function saved(message, item) {
    setConflict('');
    setNotice(message);
    if (item?.id) {
      setSelectedId(item.id);
      if (date) setDay(item.appointmentDateTime.slice(0, 10));
    }
  }

  return <section className="page-content">
    <PageHeading title={user.role === 'USER' ? 'Randevularım' : 'Randevular'}>
      <ActionButton tone="primary" icon="plus" href="#/appointments/new">Randevu oluştur</ActionButton>
    </PageHeading>
    <div className="tools appointment-tools">
      <SearchBox id="appointment-search" value={search} onChange={setSearch} />
      <select id="appointment-status" aria-label="Durum" value={status} onChange={(event) => setStatus(event.target.value)}>
        <option value="">Tüm durumlar</option>
        {Object.entries(STATUS_LABELS).map(([key, label]) => <option value={key} key={key}>{label}</option>)}
        {user.role !== 'USER' && <option value="unassigned">Personel atanmamış</option>}
        {user.role === 'STAFF' && <option value="mine">Bana atananlar</option>}
      </select>
      <DayPicker value={date} onChange={(value) => { setDay(value); setNotice(''); setConflict(''); }} allowAll />
    </div>
    {conflict && <div className="form-error" role="alert">{conflict}</div>}
    {notice && <div className="success-notice" role="status">{notice}
      <button aria-label="Bildirimi kapat" onClick={() => setNotice('')}>×</button></div>}
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> :
      selected ? <div className="panes">
        <div className="pane-list" aria-label="Randevu listesi" role="group">
          {rows.map((item) => <ListRow key={item.id} active={item === selected}
            onClick={() => { setSelectedId(item.id); setNotice(''); setConflict(''); }}>
            <time dateTime={item.appointmentDateTime}>{item.appointmentDateTime.slice(11, 16)}</time>
            <span className="row-title"><strong>{formatPlate(item.plate)}</strong>
              <small>{!date && displayDay(item.appointmentDateTime, 'medium') + ' · '}{item.requestDescription}</small></span>
            <StatusBadge status={item.status} />
          </ListRow>)}
        </div>
        <AppointmentPanel key={selected.id} item={selected} user={user} retry={retry} onSaved={saved}
          onDeleted={(message) => {
            setDay(date);
            setSelectedId(null);
            saved(message);
            retry();
          }}
          onConflict={(message) => { setNotice(''); setConflict(message); }} />
      </div> : <div className="empty-state"><h2>Randevu bulunmuyor</h2>
        {entries.length > 0 && <ActionButton icon="refresh" onClick={() => { setStatus(''); setSearch(''); setDay(''); }}>Tüm randevuları göster</ActionButton>}
      </div>}
  </section>;
}
