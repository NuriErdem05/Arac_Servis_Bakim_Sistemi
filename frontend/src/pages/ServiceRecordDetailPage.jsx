import { useCallback } from 'react';
import ActionButton from '../components/ActionButton';
import AsyncState from '../components/AsyncState';
import Icon from '../components/Icon';
import PageHeading from '../components/PageHeading';
import { Facts } from '../components/Workspace';
import { useResource } from '../hooks/useResource';
import { useRecordAppointment } from '../hooks/useRecordAppointment';
import DeleteAction from '../components/DeleteAction';
import { deleteServiceRecord, getServiceRecord } from '../services/serviceRecordService';
import { formatMoney, serviceRecordLabel } from '../utils/service';
import { displayDay } from '../utils/appointment';
import { formatNumber, formatPlate } from '../utils/vehicle';

function RecordActions({ item, onDeleted }) {
  const message = item.appointmentId
    ? 'Kaydı silerseniz bağlı randevu yeniden açılır. Bakım planı ve kilometre güncellenir. Silme işlemi geri alınamaz.'
    : 'Servis kaydı kalıcı olarak silinecek. Bakım planı ve kilometre kalan bilgilere göre güncellenecek.';
  return <>
    <ActionButton tone="primary" icon="edit" href={'#/service-records/' + item.id + '/edit'}>Kaydı düzenle</ActionButton>
    <DeleteAction label="Kaydı sil" title="Servis kaydı silinsin mi?"
      subject={[formatPlate(item.plate), displayDay(item.serviceDate), serviceRecordLabel(item)].join(' · ')}
      description={message} remove={() => deleteServiceRecord(item.id)} onDeleted={onDeleted} />
  </>;
}

export function RecordDetails({ item, preview = false, readOnly = false, onDeleted }) {
  const appointment = useRecordAppointment(item);
  const path = '#/service-records/' + item.id;
  const title = <div className="identity">
    <h2>{formatPlate(item.plate)}</h2>
    <p>{serviceRecordLabel(item)}</p>
  </div>;
  const total = <div className="total"><span>Toplam maliyet<strong>{formatMoney(item.cost)}</strong></span></div>;
  const facts = <Facts rows={[
    ...(!preview ? [['İşlem tarihi', displayDay(item.serviceDate)]] : []),
    ['İşlem kilometresi', formatNumber(item.mileage) + ' km'],
    ['Personel', item.performedByName || 'Belirtilmedi'],
    [appointment.label, appointment.value],
  ]} />;
  const notes = <div className="record-description">
    <h2>Yapılan işlem</h2>
    <p>{item.description}</p>
    {(!preview || readOnly) && <><h2>Değiştirilen parçalar</h2><p>{item.replacedParts || 'Parça değişimi belirtilmedi.'}</p></>}
  </div>;
  if (preview) return <section className="preview record-preview" aria-label="Servis kaydı detayı">
    <div className="spread">
      {readOnly ? <strong>Servis kaydı</strong> :
        <a className="record-link" href={path}>Kaydın ayrıntılarını gör <Icon name="next" size={14} /></a>}
      <span>İşlem tarihi · <time dateTime={item.serviceDate}>{displayDay(item.serviceDate)}</time></span></div>
    {title}{facts}{notes}
    <div className="preview-footer spread">{total}
      {!readOnly && <div className="button-row"><RecordActions item={item} onDeleted={onDeleted} /></div>}
    </div>
  </section>;
  return <>
    <div className="spread headline">{title}{total}</div>
    <div className="columns"><div><h2>Kayıt bilgileri</h2>{facts}</div>{notes}</div>
  </>;
}

export default function ServiceRecordDetailPage({ id, onSaved }) {
  const loader = useCallback((signal) => getServiceRecord(id, signal), [id]);
  const { data, loading, error, retry } = useResource(loader);
  return <section className="page-content">
    <a className="back-link" href="#/service-records"><Icon name="back" size={17} />Servis kayıtlarına dön</a>
    <PageHeading title="Servis kaydı detayı">{data && !error && !loading && <RecordActions item={data}
      onDeleted={() => onSaved('Servis kaydı silindi.', '/service-records')} />}</PageHeading>
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : data && <RecordDetails item={data} />}
  </section>;
}
