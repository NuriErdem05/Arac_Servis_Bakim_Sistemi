import { useRef, useState } from 'react';
import { updateMileage } from '../services/vehicleService';
import { displayDay } from '../utils/appointment';
import { formatNumber, formatPlate } from '../utils/vehicle';
import Icon from './Icon';
import ActionButton from './ActionButton';
import './vehicle-mileage.css';

export default function VehicleMileage({ vehicle, editable, onSaved }) {
  const dialog = useRef(null);
  const field = useRef(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const mileage = formatNumber(vehicle.currentMileage) + ' km';

  function openEditor() {
    setError('');
    field.current.value = '';
    dialog.current.showModal();
    field.current.focus();
  }

  async function save(event) {
    event.preventDefault();
    if (saving) return;
    const value = field.current.value.trim();
    const reading = Number(value.replaceAll('.', ''));
    if (!/^(?:\d+|\d{1,3}(?:\.\d{3})+)$/.test(value) || reading > 2147483647) {
      setError('Kilometreyi tam sayı olarak girin.');
      field.current.focus();
      return;
    }
    if (reading < vehicle.currentMileage) {
      setError('Kilometre ' + mileage + ' değerinden düşük olamaz.');
      field.current.focus();
      return;
    }
    setError('');
    setSaving(true);
    try {
      const updated = await updateMileage(vehicle.id, reading);
      if (!dialog.current?.open) return;
      dialog.current.close();
      onSaved(updated);
    } catch (failure) {
      setError(failure.fieldErrors?.currentMileage || failure.message || 'Kilometre güncellenemedi.');
    } finally {
      setSaving(false);
    }
  }

  return <div className="total vehicle-mileage">
    <Icon name="gauge" size={40} />
    <div>
      <div className="mileage-caption">
        Güncel kilometre
        {editable && <button type="button" className="mileage-edit" aria-label="Kilometreyi güncelle"
          aria-haspopup="dialog" onClick={openEditor}><Icon name="edit" size={14} />Güncelle</button>}
      </div>
      <strong>{mileage}</strong>
      <small>{vehicle.mileageUpdatedOn
        ? <>Son güncelleme · <time dateTime={vehicle.mileageUpdatedOn}>{displayDay(vehicle.mileageUpdatedOn)}</time></>
        : 'Güncelleme tarihi bilinmiyor'}</small>
    </div>
    {editable && <dialog ref={dialog} className="confirm-dialog mileage-dialog" aria-labelledby="mileage-title"
      onCancel={(event) => { if (saving) event.preventDefault(); }}>
      <form onSubmit={save}>
        <h2 id="mileage-title">Kilometreyi güncelle</h2>
        <p>{formatPlate(vehicle.plate)} · Kayıtlı değer {mileage}</p>
        <div className="form-field">
          <label htmlFor="new-mileage">Gösterge değeri (km)</label>
          <input id="new-mileage" ref={field} inputMode="numeric" autoComplete="off" disabled={saving}
            placeholder="Kilometreyi girin" aria-invalid={Boolean(error)} aria-describedby="mileage-feedback"
            onChange={() => setError('')} />
          <div id="mileage-feedback" aria-live="polite" className={error ? 'field-error' : 'field-hint'}>
            {error || 'Kaydettikten sonra kilometreyi düşüremezsiniz.'}
          </div>
        </div>
        <div className="button-row confirm-dialog-actions">
          <ActionButton disabled={saving} onClick={() => dialog.current.close()}>Vazgeç</ActionButton>
          <ActionButton type="submit" tone="primary" disabled={saving}>{saving ? 'Kaydediliyor…' : 'Kaydet'}</ActionButton>
        </div>
      </form>
    </dialog>}
  </div>;
}
