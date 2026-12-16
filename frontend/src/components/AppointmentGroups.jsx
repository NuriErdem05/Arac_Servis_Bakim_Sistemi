import Icon from './Icon';
import StatusBadge from './StatusBadge';
import { displayDay, localDate } from '../utils/appointment';
import { formatPlate } from '../utils/vehicle';

export default function AppointmentGroups({ rows }) {
  const today = localDate();
  return <div className="flow">
    {rows.map((item) => <a className="event" data-status={item.status} key={item.id} href={'#/appointments/' + item.id}>
      <time dateTime={item.appointmentDateTime}>
        {!item.appointmentDateTime.startsWith(today) && <small>{displayDay(item.appointmentDateTime, 'medium')}</small>}
        {item.appointmentDateTime.slice(11, 16)}
      </time>
      <span className="event-task">{item.requestDescription}<small>{formatPlate(item.plate)}
        {item.status === 'CONFIRMED' && item.assignedStaffName && ' · ' + item.assignedStaffName}</small></span>
      <StatusBadge status={item.status} /><Icon name="next" size={16} />
    </a>)}
  </div>;
}
