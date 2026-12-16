import { useCallback } from 'react';
import AsyncState from '../components/AsyncState';
import Icon from '../components/Icon';
import VehicleForm from '../components/VehicleForm';
import { useResource } from '../hooks/useResource';
import { createVehicle, getVehicleOwners } from '../services/vehicleService';
import { ROLE_LABELS } from '../utils/access';

export default function VehicleCreatePage({ user, scope, onSaved }) {
  const service = scope === 'service';
  const staff = user.role === 'STAFF';
  const backPath = service ? '/service/vehicles' : '/vehicles';
  const backLabel = staff ? 'Araçlara dön' : service ? 'Servis araçlarına dön' : 'Araçlarıma dön';
  const loadOwners = useCallback((signal) => service ? getVehicleOwners(signal) : [], [service]);
  const { data, loading, error, retry } = useResource(loadOwners);
  const owners = (data ?? []).map(({ id, fullName, email, role }) => ({
    value: id,
    label: id === user.id
      ? `Kendim · ${fullName}`
      : `${fullName} · ${ROLE_LABELS[role]} · ${email}`,
  }));

  async function handleSave(values, ownerId) {
    await createVehicle(values, ownerId);
    onSaved('Araç kaydı oluşturuldu.', backPath);
  }

  return (
    <section className="page-content form-page">
      <a className="back-link" href={'#' + backPath}><Icon name="back" size={17} />{backLabel}</a>
      <div className="page-heading">
        <div>
          <h1 id="page-title" tabIndex={-1}>Yeni araç ekle</h1>
        </div>
      </div>
      {service && (loading || error) ? <AsyncState loading={loading} error={error} retry={retry} /> : (
        <div className="form-layout">
          <VehicleForm cancelHref={'#' + backPath} owners={service ? owners : undefined} onSave={handleSave} />
        </div>
      )}
    </section>
  );
}
