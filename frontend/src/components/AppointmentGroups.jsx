import GroupedList from './GroupedList';
import StatusBadge from './StatusBadge';

const dayFormat = new Intl.DateTimeFormat('tr-TR', { dateStyle: 'long' });
const timeFormat = new Intl.DateTimeFormat('tr-TR', { timeStyle: 'short' });

function displayDate(value, formatter, fallback) {
  const date = value ? new Date(value) : null;
  return date && Number.isFinite(date.getTime()) ? formatter.format(date) : fallback;
}

function appointmentDay({ appointmentDateTime }) {
  return displayDate(appointmentDateTime, dayFormat, 'Tarih belirtilmedi');
}

function appointmentRow(item) {
  const hour = displayDate(item.appointmentDateTime, timeFormat, '—');
  const staff = item.status !== 'PENDING' && item.assignedStaffName ? item.assignedStaffName : 'Atanmadı';

  return (
    <>
      <time className="grouped-time" dateTime={item.appointmentDateTime}>{hour}</time>
      <div className="grouped-primary">
        <strong>{item.requestDescription}</strong>
        <span className="plate-text">{item.plate}</span>
      </div>
      <span className="grouped-staff"><span className="sr-only">Personel </span>{staff}</span>
      <div className="grouped-status"><StatusBadge status={item.status} /></div>
      <div className="grouped-actions">
        <a className="grouped-link" href={`#/appointments/${item.id}`} aria-label={`${item.plate} randevu detayını aç`}>Detay</a>
      </div>
    </>
  );
}

export default function AppointmentGroups({ rows, heading }) {
  return <GroupedList rows={rows} groupBy={appointmentDay} renderRow={appointmentRow} className="appointment-groups" heading={heading} />;
}
