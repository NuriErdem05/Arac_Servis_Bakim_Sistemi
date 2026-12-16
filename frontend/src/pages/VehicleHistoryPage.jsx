import { useCallback, useState } from 'react';
import { getVehicles, getServiceVehicle } from '../services/vehicleService';
import { getVehicleHistory, getOwnerVehicleHistory, getStaffVehicleHistory } from '../services/serviceRecordService';
import { useResource } from '../hooks/useResource';
import { formatPlate } from '../utils/vehicle';
import { formatMoney, serviceRecordLabel, SERVICE_LABELS } from '../utils/service';
import { displayDay } from '../utils/appointment';
import Icon from '../components/Icon';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';
import ServiceRecordTable from '../components/ServiceRecordTable';
import { ListRow } from '../components/Workspace';
import { RecordDetails } from './ServiceRecordDetailPage';

function TypeFilter({ value, onChange }) {
  return <select aria-label="İşlem türü" value={value} onChange={(event) => onChange(event.target.value)}>
    <option value="">Tüm işlemler</option>
    {Object.entries(SERVICE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
  </select>;
}

function OwnerRecords({ rows }) {
  const [selectedId, setSelectedId] = useState(null);
  const selected = rows.find((item) => item.id === selectedId) || rows[0];
  return <div className="panes">
    <div className="pane-list" role="group" aria-label="Servis kayıtları">
      {rows.map((item) => <ListRow key={item.id} active={selected === item} onClick={() => setSelectedId(item.id)}>
        <span className="row-title">
          <strong>{serviceRecordLabel(item)}</strong>
          <small>{displayDay(item.serviceDate, 'medium')} · {item.description}</small>
        </span>
        <span>{formatMoney(item.cost)}</span>
      </ListRow>)}
    </div>
    <RecordDetails item={selected} preview readOnly />
  </div>;
}

function AppointmentRecord({ vehicleId, ownerId, appointmentId }) {
  const load = useCallback(async (signal) => {
    const records = await getOwnerVehicleHistory(vehicleId, ownerId, signal);
    return records.find((item) => String(item.vehicleId) === vehicleId
      && item.appointmentId != null && String(item.appointmentId) === appointmentId);
  }, [vehicleId, ownerId, appointmentId]);
  const { data, loading, error, retry } = useResource(load);
  return <section className="page-content">
    <a className="back-link" href={`#/vehicles/${vehicleId}/history`}><Icon name="back" size={17} />Aracın tüm servis kayıtları</a>
    <PageHeading title="Servis kaydı detayı" />
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> :
      data ? <RecordDetails item={data} readOnly /> : <p>Bu randevuya bağlı bir servis kaydı bulunamadı.</p>}
  </section>;
}

export default function VehicleHistoryPage({ id, user, appointmentId = null, navigate }) {
  const isOwner = user.role === 'USER';
  if (isOwner && id && appointmentId !== null) {
    return <AppointmentRecord vehicleId={id} ownerId={user.id} appointmentId={appointmentId} />;
  }
  return <History id={id} user={user} isOwner={isOwner} navigate={navigate} />;
}

function History({ id, user, isOwner, navigate }) {
  const [type, setType] = useState('');
  const loader = useCallback(async (signal) => {
    if (isOwner) {
      const vehicles = await getVehicles(signal);
      const vehicle = id ? vehicles.find((item) => String(item.id) === id) : vehicles[0];
      const records = vehicle ? await getOwnerVehicleHistory(vehicle.id, user.id, signal) : [];
      return { vehicles, vehicle, records };
    }
    const [vehicle, records] = await Promise.all([
      getServiceVehicle(id, signal),
      user.role === 'STAFF' ? getStaffVehicleHistory(id, user.id, signal) : getVehicleHistory(id, signal),
    ]);
    return { vehicle, records };
  }, [id, isOwner, user.id, user.role]);
  const { data, loading, error, retry } = useResource(loader);
  const rows = (data?.records || []).filter((item) => !type || item.serviceType === type)
    .sort((a, b) => b.serviceDate.localeCompare(a.serviceDate) || b.id - a.id);
  const vehicle = data?.vehicle;
  const filter = <TypeFilter value={type} onChange={setType} />;
  if (isOwner) return <section className="page-content owner-history">
    <PageHeading title="Servis kayıtlarım" />
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> :
      !vehicle ? <div className="empty-state"><h2>{id ? 'Araç bulunamadı' : 'Kayıtlı aracınız yok'}</h2></div> : <>
        <div className="tools record-tools">
          <select aria-label="Araç seç" value={vehicle.id}
            onChange={(event) => navigate('/vehicles/' + event.target.value + '/history')}>
            {data.vehicles.map((item) => <option key={item.id} value={item.id}>
              {formatPlate(item.plate)} · {item.brand} {item.model}
            </option>)}
          </select>
          {filter}
        </div>
        {rows.length ? <OwnerRecords rows={rows} /> : <div className="empty-state">
          <h2>{type ? 'Bu işlem türünde kayıt bulunmuyor' : 'Bu araç için henüz servis kaydı yok'}</h2>
        </div>}
      </>}
  </section>;

  return <section className="page-content">
    <a className="back-link" href={`#/service/vehicles/${id}`}><Icon name="back" size={17} />Araç detayına dön</a>
    <PageHeading title="Bakım ve onarım geçmişi" />
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : vehicle && <>
      <div className="spread headline">
        <div className="identity">
          <h2>{formatPlate(vehicle.plate)}</h2>
          <p>{vehicle.brand} {vehicle.model}{vehicle.owner && ' · ' + vehicle.owner.fullName}</p>
        </div>
        {filter}
      </div>
      {rows.length ? <ServiceRecordTable showDetails={user.role === 'ADMIN'} rows={rows} /> : <p>Servis kaydı bulunmuyor.</p>}
    </>}
  </section>;
}
