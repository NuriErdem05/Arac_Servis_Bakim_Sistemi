import { useVehicles } from '../hooks/useVehicles';
import { updateVehicle, updateServiceVehicle } from '../services/vehicleService';
import VehicleForm from '../components/VehicleForm';
import AsyncState from '../components/AsyncState';
import Icon from '../components/Icon';

export default function VehicleEditPage({ id, onSaved, scope = 'owner' }) {
  const basePath = scope === 'service' ? '/service/vehicles' : '/vehicles';
  const { data: vehicle, loading, error, retry } = useVehicles(id, scope);

  async function handleSave(values) {
    await (scope === 'service' ? updateServiceVehicle : updateVehicle)(id, values);
    onSaved('Araç bilgileri güncellendi.', basePath + '/' + id);
  }

  return (
    <section className="page-content form-page">
      <a className="back-link" href={'#' + basePath + '/' + id}><Icon name="back" size={17} />Araç detayına dön</a>
      <div className="page-heading">
        <div>
          <h1 id="page-title" tabIndex={-1}>Aracı düzenle</h1>
        </div>
      </div>
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : vehicle && <div className="form-layout"><VehicleForm cancelHref={'#' + basePath + '/' + id} key={vehicle.id} initialVehicle={vehicle} onSave={handleSave} /></div>}
    </section>
  );
}
