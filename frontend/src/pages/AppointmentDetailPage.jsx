import { useCallback, useRef, useState } from 'react';
import { assignStaff, deleteAppointment, getAppointment, getAssignableStaff, rescheduleAppointment, updateStatus } from '../services/appointmentService';
import { getAvailableSlots } from '../services/calendarService';
import { useResource } from '../hooks/useResource';
import { staffOptions } from '../utils/account';
import { Facts, MoreActions } from '../components/Workspace';
import { formatPlate } from '../utils/vehicle';
import { displayDay, formatDate, localDate } from '../utils/appointment';
import { recordCreateHref } from '../utils/service';
import ActionButton from '../components/ActionButton';
import AsyncState from '../components/AsyncState';
import ConfirmDialog from '../components/ConfirmDialog';
import EntryForm from '../components/EntryForm';
import Icon from '../components/Icon';
import PageHeading from '../components/PageHeading';
import StatusBadge from '../components/StatusBadge';

function RescheduleForm({ item, onSaved }) {
  const { data, loading, error, retry } = useResource(getAvailableSlots);
  const slots = (data ?? []).filter((slot) => slot.start !== item.appointmentDateTime);
  const days = [...new Set(slots.map((slot) => slot.start.slice(0, 10)))];
  function fields({ day }) {
    return [
      { name: 'day', label: 'Yeni tarih', type: 'select', options: days.map((date) => ({ value: date, label: formatDate(date) })) },
      { name: 'time', label: 'Yeni geliş saati', type: 'select', options: slots.filter((slot) => slot.start.startsWith(day + 'T'))
        .map((slot) => ({ value: slot.start, label: slot.start.slice(11, 16) })) },
    ];
  }
  async function save({ time }) {
    try {
      onSaved(await rescheduleAppointment(item.id, time));
    } catch (failure) {
      if (failure.status === 409) retry();
      throw failure;
    }
  }
  if (loading || error) return <AsyncState loading={loading} error={error} retry={retry} />;
  if (!slots.length) return <p>Başka boş geliş saati bulunmuyor.</p>;
  return <EntryForm initialValues={{ day: '', time: '' }} fields={fields}
    validate={({ day, time }) => !days.includes(day) ? { day: 'Gün seçin.' }
      : !slots.some((slot) => slot.start === time && time.startsWith(day + 'T')) ? { time: 'Boş bir saat seçin.' } : {}}
    onValuesChange={(next, name) => name === 'day' ? { ...next, time: '' } : next}
    onSave={save} submitLabel="Yeni saati kaydet" />;
}

export default function AppointmentDetailPage({ id, user, onSaved }) {
  const loader = useCallback((signal) => getAppointment(id, user, signal), [id, user]);
  const { data: item, loading, error, retry } = useResource(loader);
  const [conflict, setConflict] = useState('');
  const [notice, setNotice] = useState('');
  return <section className="page-content">
    <a className="back-link" href="#/appointments"><Icon name="back" size={17} />Randevulara dön</a>
    <PageHeading title="Randevu detayı">{item && <StatusBadge status={item.status} />}</PageHeading>
    {conflict && <div className="form-error" role="alert">{conflict}</div>}
    {notice && <div className="success-notice" role="status">{notice}</div>}
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> :
      item && <AppointmentPanel item={item} user={user} retry={retry} onDeleted={(message) => onSaved(message, '/appointments')}
        onSaved={(message) => { setConflict(''); setNotice(message); }}
        onConflict={(message) => { setNotice(''); setConflict(message); }} standalone />}
  </section>;
}

export function AppointmentPanel({ item, user, onSaved, onDeleted, retry, onConflict, standalone = false }) {
  const id = item.id;
  const isStaff = user.role === 'STAFF';
  const manages = user.role !== 'USER';
  const [staffId, setStaffId] = useState('');
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState('');
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [cancelStatus, setCancelStatus] = useState('CANCELLED');
  const [changingStaff, setChangingStaff] = useState(false);
  const [rescheduling, setRescheduling] = useState(false);
  const inFlight = useRef(false);
  const status = item?.status;
  const active = ['PENDING', 'CONFIRMED', 'EXPIRED'].includes(status);
  const canDelete = ['PENDING', 'EXPIRED', 'CANCELLED'].includes(status) && (manages || !item.noShow);
  const canViewRecord = user.role === 'USER' && status === 'COMPLETED';
  const assignedToMe = item?.assignedStaffId === user.id;
  const canAssign = manages && status === 'CONFIRMED' && (user.role === 'ADMIN' || !item.assignedStaffId);
  const canApprove = manages && status === 'PENDING' && (!isStaff || item.ownerId !== user.id);
  const canReschedule = active && !item.arrivedAt;
  const canCancel = active && (manages || !item.arrivedAt);
  const canMarkNoShow = manages && status === 'CONFIRMED' && !item.arrivedAt
    && new Date(item.appointmentDateTime) < new Date();
  const canSaveRecord = status === 'CONFIRMED' && item.assignedStaffId && (user.role === 'ADMIN' || assignedToMe)
    && item.appointmentDateTime.slice(0, 10) <= localDate();
  const showAssignment = canAssign && changingStaff;
  const loadStaff = useCallback((signal) => showAssignment ? getAssignableStaff(id, signal) : [], [showAssignment, id]);
  const staff = useResource(loadStaff);

  function saved(text, updated) {
    onSaved(text, updated);
    setFailure('');
    setStaffId('');
    setChangingStaff(false);
    setRescheduling(false);
    retry();
    staff.retry();
  }

  async function mutate(operation, success, after = saved) {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setFailure('');
    try {
      after(success, await operation());
    } catch (reason) {
      setFailure(reason.message || 'İşlem tamamlanamadı.');
      if (reason.status === 409) {
        onConflict(reason.message || 'Randevu güncellendi. Bilgileri tekrar kontrol edin.');
        retry();
      }
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  const time = item.appointmentDateTime.slice(11, 16);
  const personnel = item.assignedStaffName || (status === 'CONFIRMED' ? 'Atama bekleniyor' : 'Belirtilmedi');
  const facts = [
    ...(!standalone ? [['Randevu zamanı', displayDay(item.appointmentDateTime) + ' · ' + time, 'calendar']] : []),
    ...(item.noShow ? [['İptal nedeni', 'Araç servise gelmedi', 'info']] : []),
    ...(['CONFIRMED', 'COMPLETED'].includes(status) ? [['Personel', personnel, 'user']] : []),
  ];

  return <section className={standalone ? 'appointment-full split-layout' : 'preview appointment-preview'}>
    <div className="appointment-identity">
      {!standalone && <div className="spread"><strong>Randevu detayı</strong><StatusBadge status={status} /></div>}
      <h2>{formatPlate(item.plate)}</h2>
      <p>{item.requestDescription}</p>
    </div>
    <div className="appointment-body">
      {standalone && <div className="arrival"><Icon name="calendar" /> Randevu zamanı
        <h3>{displayDay(item.appointmentDateTime, 'full')}</h3><strong>{time}</strong></div>}
      {facts.length > 0 && <Facts rows={facts} />}
      {failure && <div className="form-error" role="alert">{failure}</div>}
      {(canApprove || canSaveRecord || canViewRecord || canReschedule || canAssign || canCancel || canDelete) &&
        <div className="button-row inline-actions">
          {canViewRecord && <ActionButton tone="primary" icon="eye"
            href={`#/vehicles/${item.vehicleId}/history?appointmentId=${id}`}>Servis kaydını gör</ActionButton>}
          {canApprove && <ActionButton tone="primary" icon="check" disabled={busy}
            onClick={() => mutate(() => updateStatus(id, 'CONFIRMED'), 'Randevu onaylandı ve personel atandı.')}>Randevuyu onayla</ActionButton>}
          {canSaveRecord && <ActionButton tone="primary" icon="plus"
            href={recordCreateHref(item.vehicleId, item.id)}>Servis kaydı oluştur</ActionButton>}
          {canReschedule && <ActionButton icon={rescheduling ? 'close' : 'clock'} disabled={busy} aria-expanded={rescheduling}
            onClick={() => { setChangingStaff(false); setRescheduling(!rescheduling); }}>{rescheduling ? 'Saat seçimini kapat' : 'Saati değiştir'}</ActionButton>}
          {(canAssign || canCancel || canDelete) && <MoreActions disabled={busy}>
            {canAssign && <ActionButton icon="users" aria-expanded={showAssignment}
              onClick={() => { setRescheduling(false); setChangingStaff(!changingStaff); }}>
              {showAssignment ? 'Atamayı kapat' : item.assignedStaffId ? 'Personeli değiştir' : 'Personel ata'}
            </ActionButton>}
            {canCancel && <ActionButton tone="danger" icon="close"
              onClick={() => { setCancelStatus('CANCELLED'); setConfirmCancel(true); }}>Randevuyu iptal et</ActionButton>}
            {canDelete && <ActionButton tone="danger" icon="trash"
              onClick={() => setConfirmDelete(true)}>Randevuyu sil</ActionButton>}
          </MoreActions>}
        </div>}
      {canReschedule && rescheduling && <section className="inline-editor"><h2>Geliş saatini değiştir</h2>
        <RescheduleForm item={item} onSaved={(updated) => saved('Randevu saati değiştirildi.', updated)} />
      </section>}

      {showAssignment && <section className="inline-editor">
        <h2>Personel ataması</h2>
        {staff.loading || staff.error ? <AsyncState loading={staff.loading} error={staff.error} retry={staff.retry} /> :
          !staff.data?.length ? <p>Atanabilecek aktif personel bulunmuyor.</p> :
            <form className="assignment-form" onSubmit={(event) => {
              event.preventDefault();
              if (staffId) void mutate(() => assignStaff(id, staffId), 'Personel ataması kaydedildi.');
            }}>
              <div className="form-field">
                <label htmlFor="staff-id">Personel</label>
                <select id="staff-id" value={staffId || (item.assignedStaffId ? String(item.assignedStaffId) : '')} onChange={(event) => setStaffId(event.target.value)} disabled={busy} required>
                  <option value="">Personel seçin</option>
                  {staffOptions(staff.data).map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
                </select>
              </div>
              <div className="button-row inline-actions">
                <ActionButton type="submit" icon="users" disabled={busy || !staffId}>Personel atamasını kaydet</ActionButton>
              </div>
            </form>}
      </section>}
    </div>
    {confirmDelete && <ConfirmDialog destructive title="Randevu silinsin mi?"
      subject={[formatPlate(item.plate), displayDay(item.appointmentDateTime), time].join(' · ')}
      description="Randevu geçmişten kalıcı olarak silinecek. Bu işlem geri alınamaz."
      confirmLabel="Randevuyu sil" onCancel={() => setConfirmDelete(false)}
      onConfirm={() => {
        setConfirmDelete(false);
        void mutate(() => deleteAppointment(id), 'Randevu silindi.', onDeleted);
      }} />}
    {confirmCancel && <ConfirmDialog
      title="Randevu iptal edilsin mi?"
      description="Randevu iptal edilir ve geçmişte görünmeye devam eder."
      confirmLabel="Randevuyu iptal et"
      destructive onCancel={() => setConfirmCancel(false)}
      onConfirm={() => {
        setConfirmCancel(false);
        void mutate(() => updateStatus(id, cancelStatus), 'Randevu iptal edildi.');
      }}>
        {canMarkNoShow && <div className="form-field">
          <label htmlFor="appointment-cancel-reason">İptal nedeni</label>
          <select id="appointment-cancel-reason" value={cancelStatus} onChange={(event) => setCancelStatus(event.target.value)}>
            <option value="CANCELLED">Belirtilmedi</option>
            <option value="NO_SHOW">Gelmedi</option>
          </select>
        </div>}
      </ConfirmDialog>}
  </section>;
}
