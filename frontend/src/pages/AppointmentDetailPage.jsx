import Icon from '../components/Icon';
import { useCallback, useRef, useState } from 'react';
import { getAppointment, getAssignableStaff, assignStaff, updateStatus } from '../services/appointmentService';
import { useResource } from '../hooks/useResource';
import { accountLabel } from '../utils/account';
import { formatDate } from '../utils/appointment';
import { recordCreateHref } from '../utils/service';
import AsyncState from '../components/AsyncState';
import ConfirmDialog from '../components/ConfirmDialog';
import PageHeading from '../components/PageHeading';
import StatusBadge from '../components/StatusBadge';

export default function AppointmentDetailPage({ id, user }) {
  const isAdmin = user.role === 'ADMIN';
  const isStaff = user.role === 'STAFF';
  const vehicleBase = user.role === 'USER' ? '#/vehicles' : '#/service/vehicles';
  const loader = useCallback((signal) => getAppointment(id, user, signal), [id, user]);
  const { data: item, loading, error, retry } = useResource(loader);
  const [staffId, setStaffId] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [failure, setFailure] = useState('');
  const [confirmCancellation, setConfirmCancellation] = useState(false);
  const inFlight = useRef(false);
  const pending = item?.status === 'PENDING';
  const closed = item && ['COMPLETED', 'CANCELLED'].includes(item.status);
  const canAssign = isAdmin && Boolean(item) && !closed;
  const loadStaff = useCallback((signal) => canAssign ? getAssignableStaff(id, signal) : [], [canAssign, id]);
  const staff = useResource(loadStaff);
  async function mutate(operation, success) {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true); setFailure(''); setMessage('');
    try {
      await operation();
      setMessage(success);
      retry();
      staff.retry();
    } catch (reason) {
      setFailure(reason.message || 'İşlem tamamlanamadı.');
      if (reason.status === 409) {
        retry();
        staff.retry();
      }
    }
    finally { inFlight.current = false; setBusy(false); }
  }
  function assign(event) {
    event.preventDefault();
    if (!staff.data?.some((member) => String(member.id) === staffId)) {
      setFailure('Listeden bir personel seçin.');
      return;
    }
    if (pending) {
      void mutate(() => updateStatus(id, 'CONFIRMED', staffId), 'Randevu onaylandı.');
    } else {
      void mutate(() => assignStaff(id, staffId), 'Personel ataması kaydedildi.');
    }
  }
  return <section className="page-content"><a className="back-link" href="#/appointments"><Icon name="back" size={17} />Randevulara dön</a><PageHeading title="Randevu detayı" description="Talep, randevu durumu ve servis bilgileri." />
    {message && <div className="success-notice" role="status">{message}</div>}{failure && <div className="form-error" role="alert">{failure}</div>}
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : item && <>
      <section className="detail-panel"><div className="section-heading"><h2 className="plate-text">{item.plate}</h2><StatusBadge status={item.status} /></div><dl className="detail-specs">{[['Tarih ve saat', formatDate(item.appointmentDateTime, true)], ['Personel', !pending && item.assignedStaffName ? accountLabel(item.assignedStaffName, isAdmin ? item.assignedStaffNumber : undefined) : 'Atanmadı'], ['Randevu numarası', item.id], ['Talep', item.requestDescription]].map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl></section>
      <div className="button-row section-actions">
        {!isStaff && <a className="button button-secondary" href={vehicleBase + '/' + item.vehicleId}>Araç detayı</a>}
        {(!isStaff || item.status !== 'CANCELLED') && <a className="button button-secondary" href={vehicleBase + '/' + item.vehicleId + '/history'}>Bakım geçmişi</a>}
        {isStaff && item.status === 'CONFIRMED' && <a className="button button-primary" href={recordCreateHref(item.vehicleId, item.id)}>Servis kaydı oluştur</a>}
      </div>
      {canAssign && (
        <section className="detail-panel">
          <h2>{pending ? 'Randevuyu onayla' : 'Personel ataması'}</h2>
          {staff.loading || staff.error ? (
            <AsyncState loading={staff.loading} error={staff.error} retry={staff.retry} />
          ) : !staff.data?.length ? (
            <p className="section-description">Bu saat için atanabilecek personel bulunmuyor.</p>
          ) : (
            <form className="assignment-form" onSubmit={assign}>
              <div className="form-field">
                <label htmlFor="staff-id">Personel</label>
                <select id="staff-id" value={staffId} onChange={(event) => setStaffId(event.target.value)} disabled={busy} required>
                  <option value="">Personel seçin</option>
                  {staff.data.map((member) => (
                    <option key={member.id} value={member.id}>{accountLabel(member.name, member.accountNumber)}</option>
                  ))}
                </select>
              </div>
              <button className={pending ? 'button button-primary' : 'button button-secondary'} type="submit" disabled={busy}>
                {pending ? 'Personeli ata ve onayla' : 'Personeli değiştir'}
              </button>
            </form>
          )}
        </section>
      )}
      {isAdmin && !closed && <section className="detail-panel"><h2>Randevu işlemleri</h2>
        {!pending && <p className="section-description">Servis kaydı oluşturulduğunda randevu otomatik tamamlanır.</p>}
        <div className="button-row">
        {item.status === 'CONFIRMED' && <a className="button button-primary" href={recordCreateHref(item.vehicleId, item.id)} aria-disabled={busy} onClick={(event) => { if (busy) event.preventDefault(); }}>Servis kaydı oluştur</a>}
        <button className="button button-secondary" type="button" disabled={busy} onClick={() => setConfirmCancellation(true)}>Randevuyu iptal et</button>
      </div></section>}
      {isAdmin && closed && <p className="section-description">Bu randevu kapatılmıştır. Personeli ve durumu değiştirilemez.</p>}
    </>}
    {confirmCancellation && (
      <ConfirmDialog title="Randevu iptal edilsin mi?"
        description={item?.slotId ? 'Randevu iptal edilecek ve takvimdeki bu saat boşalacak.' : 'Randevu iptal edilecek.'}
        confirmLabel="Randevuyu iptal et" destructive
        onCancel={() => setConfirmCancellation(false)}
        onConfirm={() => {
          setConfirmCancellation(false);
          void mutate(() => updateStatus(id, 'CANCELLED'), 'Randevu iptal edildi.');
        }} />
    )}
  </section>;
}
