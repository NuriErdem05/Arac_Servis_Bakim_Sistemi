import { useRef, useState } from 'react';
import ActionButton from './ActionButton';
import { lookupServiceVehicle } from '../services/vehicleService';
import { normalizePlate } from '../utils/vehicle';

export default function VehicleLookup({ onFound, forAppointment = false }) {
  const [plate, setPlate] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);

  async function lookup(event) {
    event.preventDefault();
    if (inFlight.current) return;
    setMessage('');
    setError('');
    const normalized = normalizePlate(plate);
    if (!normalized) {
      setError('Aracın plakasını girin.');
      return;
    }
    inFlight.current = true;
    setBusy(true);
    try {
      const vehicle = await lookupServiceVehicle(normalized);
      if (forAppointment && vehicle.canCreateAppointment === false) {
        setError('Yalnızca kendi aracınız veya bir müşterinin aracı için randevu oluşturabilirsiniz.');
        return;
      }
      onFound(vehicle);
      setMessage(vehicle.plate + ' araç seçeneklerine eklendi.');
    } catch (failure) {
      setError(failure.message);
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return <form className="vehicle-lookup" onSubmit={lookup}>
    <div className="form-field">
      <label htmlFor="intake-plate">Plakayla araç bul</label>
      <input id="intake-plate" value={plate} onChange={(event) => setPlate(event.target.value)}
        placeholder="Örn. 58 ABC 123" maxLength={20} disabled={busy} />
    </div>
    {message && <p role="status">{message}</p>}
    {error && <p className="field-error" role="alert">{error}</p>}
    <div className="button-row">
      <ActionButton type="submit" icon="search" disabled={busy}>{busy ? 'Aranıyor…' : 'Aracı bul'}</ActionButton>
    </div>
  </form>;
}
