import { useCallback } from 'react';
import { useResource } from '../hooks/useResource';
import { deleteVehicle, getStaffCatalogVehicle, getVehicle } from '../services/vehicleService';
import DeleteAction from '../components/DeleteAction';
import { formatNumber, formatPlate, fuelLabel } from '../utils/vehicle';
import ActionButton from '../components/ActionButton';
import AsyncState from '../components/AsyncState';
import Icon from '../components/Icon';
import VehicleMileage from '../components/VehicleMileage';
import MaintenancePlanPanel from '../components/MaintenancePlanPanel';
import PageHeading from '../components/PageHeading';
import { Facts } from '../components/Workspace';

function VehicleDeleteAction({ vehicle, onDeleted }) {
  return <DeleteAction label="Aracı sil" title="Araç silinsin mi?"
    subject={formatPlate(vehicle.plate) + ' · ' + vehicle.brand + ' ' + vehicle.model}
    description="Araç kalıcı olarak silinecek. Bağlı randevu veya servis kaydı varsa işlem gerçekleşmez."
    remove={() => deleteVehicle(vehicle.id)} onDeleted={onDeleted} />;
}

export default function VehicleDetailPage({ id, scope = 'owner', isStaff = false, previewItem, userId, onNotice, onSaved }) {
  const service = scope === 'service';
  const basePath = service ? '/service/vehicles' : '/vehicles';
  const path = '#' + basePath + '/' + id;
  const load = useCallback((signal) => {
    if (isStaff) return previewItem ?? getStaffCatalogVehicle(id, signal);
    return getVehicle(id, signal);
  }, [id, isStaff, previewItem]);
  const { data: vehicle, setData: setVehicle, loading, error, retry } = useResource(load);
  const backLabel = isStaff ? 'Araçlara dön' : service ? 'Servis araçlarına dön' : 'Araçlarıma dön';
  const ownerName = vehicle?.owner?.fullName || vehicle?.ownerName || 'Sahip bilgisi bulunmuyor';
  const mileage = formatNumber(vehicle?.currentMileage) + ' km';
  const identity = vehicle && <div className="identity">
    <h2>{formatPlate(vehicle.plate)}</h2>
    <p>{vehicle.brand} {vehicle.model}{vehicle.modelYear && ' · ' + vehicle.modelYear}</p>
  </div>;

  if (previewItem) return <section className="preview vehicle-preview" aria-label="Araç bilgileri">
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : vehicle && <>
      <div className="spread">Araç bilgileri<Icon name="car" /></div>
      {identity}
      <Facts rows={[['Araç sahibi', ownerName], ['Yakıt türü', fuelLabel(vehicle.fuelType)], ['Güncel kilometre', mileage]]} />
      <div className="spread preview-footer">
        {!isStaff && <MaintenancePlanPanel vehicleId={id} scope={scope} compact />}
        <ActionButton tone="primary" icon="arrow" href={path}>Araç detayı</ActionButton>
      </div>
    </>}
  </section>;

  const technical = vehicle && [
    ['Yakıt türü', fuelLabel(vehicle.fuelType)],
    ['Motor bilgisi', vehicle.engineInfo || 'Belirtilmedi'],
  ];
  return <section className="page-content">
    <a className="back-link" href={'#' + basePath}><Icon name="back" size={17} />{backLabel}</a>
    <PageHeading title="Araç detayı" />
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : vehicle && <>
      <div className="spread headline">
        {identity}
        <VehicleMileage vehicle={vehicle} editable={!isStaff || vehicle.ownerId === userId}
          onSaved={(updated) => {
            setVehicle(updated);
            onNotice('Kilometre güncellendi.');
          }} />
      </div>
      <div className="columns">
        <div>
          <h2>Kayıt bilgileri</h2>
          <Facts rows={[
            ['Araç sahibi', ownerName],
            ...(!isStaff || vehicle.registrationNumber
              ? [['Ruhsat belge seri numarası', vehicle.registrationNumber || 'Belirtilmedi']] : []),
            ...(!isStaff ? technical : []),
          ]} />
        </div>
        {isStaff ? <div>
          <h2>Teknik bilgiler</h2>
          <Facts rows={technical} />
        </div> : <MaintenancePlanPanel key={vehicle.currentMileage} vehicleId={id} scope={scope} />}
      </div>
      <div className="button-row inline-actions">
        {!isStaff && <ActionButton tone="primary" icon="edit" href={path + '/edit'}>Bilgileri düzenle</ActionButton>}
        {(!isStaff || vehicle.canViewHistory) && <ActionButton icon="clock" href={path + '/history'}>
          {service ? 'Bakım ve onarım geçmişi' : 'Servis kayıtlarını gör'}
        </ActionButton>}
        <VehicleDeleteAction vehicle={vehicle} onDeleted={() => onSaved('Araç silindi.', basePath)} />
      </div>
    </>}
  </section>;
}
