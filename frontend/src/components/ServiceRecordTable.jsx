import { formatMoney, serviceRecordLabel } from '../utils/service';
import { formatNumber } from '../utils/vehicle';
import { displayDay } from '../utils/appointment';
import Icon from './Icon';

export default function ServiceRecordTable({ rows, showDetails = true }) {
  const Row = showDetails ? 'a' : 'div';
  return <div className="history-flow">
    {rows.map((item) => <Row className="event" key={item.id} href={showDetails ? '#/service-records/' + item.id : undefined}>
      <time dateTime={item.serviceDate}>{displayDay(item.serviceDate, 'medium')}</time>
      <span className="event-task">{serviceRecordLabel(item)}<small>{item.description}</small></span>
      <span>{formatNumber(item.mileage)} km<small>{item.performedByName || 'Belirtilmedi'}</small></span>
      <strong>{formatMoney(item.cost)}</strong>
      {showDetails && <Icon name="next" size={16} />}
    </Row>)}
  </div>;
}
