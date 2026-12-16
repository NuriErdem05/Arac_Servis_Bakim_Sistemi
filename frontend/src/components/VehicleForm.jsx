import { useRef, useState } from 'react';
import { buildVehiclePayload, FUEL_TYPES, formatNumber, makeFormValues, validateVehicle } from '../utils/vehicle';
import Icon from './Icon';

const FIELDS = [
  { name: 'plate', label: 'Plaka', placeholder: 'Örn. 58 ABC 123', autoComplete: 'off', maxLength: 20 },
  { name: 'registrationNumber', label: 'Ruhsat belge seri numarası', placeholder: 'Örn. AB123456', maxLength: 32 },
  { name: 'brand', label: 'Marka', placeholder: 'Örn. Renault', maxLength: 100 },
  { name: 'model', label: 'Model', placeholder: 'Örn. Clio', maxLength: 100 },
  { name: 'modelYear', label: 'Model yılı', placeholder: 'Örn. 2022', type: 'number', min: 1886, max: new Date().getFullYear() + 1 },
  { name: 'fuelType', label: 'Yakıt türü', type: 'select' },
  { name: 'engineInfo', label: 'Motor bilgisi', placeholder: 'Örn. 1.0 TCe', optional: true, maxLength: 150 },
  { name: 'currentMileage', label: 'Güncel kilometre', placeholder: 'Örn. 45000', type: 'number', min: 0 },
];

export default function VehicleForm({ initialVehicle, owners, onSave, cancelHref }) {
  const [values, setValues] = useState(() => ({ ...makeFormValues(initialVehicle), ownerId: '' }));
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const inFlight = useRef(false);
  const editing = Boolean(initialVehicle);
  const errorSummary = useRef(null);
  const fields = owners ? [{
    name: 'ownerId',
    label: 'Araç sahibi',
    type: 'select',
    placeholder: 'Araç sahibi seçin',
    options: owners,
  }, ...FIELDS] : FIELDS;

  function handleChange(event) {
    const { name, value } = event.target;
    setValues((previous) => ({ ...previous, [name]: value }));
    setFieldErrors((previous) => ({ ...previous, [name]: '' }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (inFlight.current) return;
    setError('');
    const validation = validateVehicle(values, initialVehicle);
    const ownerId = Number(values.ownerId);
    if (owners && !owners.some(({ value }) => value === ownerId)) {
      validation.ownerId = 'Araç sahibini seçin.';
    }
    setFieldErrors(validation);
    if (Object.keys(validation).length) {
      document.getElementById(`vehicle-${Object.keys(validation)[0]}`)?.focus();
      return;
    }

    inFlight.current = true;
    setSaving(true);
    try {
      await onSave(buildVehiclePayload(values), owners ? ownerId : undefined);
    } catch (failure) {
      setError(failure.message || 'Araç kaydedilemedi. Tekrar deneyin.');
      setFieldErrors(failure.fieldErrors || {});
      requestAnimationFrame(() => errorSummary.current?.focus());
    } finally {
      inFlight.current = false;
      setSaving(false);
    }
  }

  function renderField(field) {
    const message = fieldErrors[field.name];
    const id = `vehicle-${field.name}`;
    const attributes = {
      id, name: field.name, value: values[field.name], onChange: handleChange,
      'aria-invalid': Boolean(message),
      'aria-describedby': message ? `${id}-error` : field.name === 'currentMileage' && editing ? 'mileage-hint' : undefined,
      required: !field.optional,
    };
    return (
      <div className={`form-field ${field.name === 'currentMileage' ? 'mileage-field' : field.name === 'ownerId' ? 'field-wide' : ''}`} key={field.name}>
        <label htmlFor={id}>{field.label}{field.optional ? <span className="optional">İsteğe bağlı</span> : <span aria-hidden="true" className="required-mark">*</span>}</label>
        {field.type === 'select'
          ? <select {...attributes}>
            <option value="">{field.placeholder || 'Yakıt türü seçin'}</option>
            {field.name === 'fuelType' && initialVehicle?.fuelType === 'OTHER' && values.fuelType === 'OTHER' && (
              <option value="OTHER" disabled hidden>Diğer (mevcut kayıt)</option>
            )}
            {(field.options || FUEL_TYPES).map(({ value, label }) => <option value={value} key={value}>{label}</option>)}
          </select>
          : <input {...attributes} type={field.type || 'text'} placeholder={field.placeholder} autoComplete={field.autoComplete || 'off'} maxLength={field.maxLength} max={field.max}
            min={field.name === 'currentMileage' ? initialVehicle?.currentMileage ?? 0 : field.min} step={field.type === 'number' ? 1 : undefined} />}
        {field.name === 'currentMileage' && editing && <small className="field-hint" id="mileage-hint">Kayıtlı kilometre: {formatNumber(initialVehicle.currentMileage)} km. Bu değer azaltılamaz.</small>}
        {message && <small className="field-error" id={`${id}-error`}>{message}</small>}
      </div>
    );
  }

  const identity = ['plate', 'registrationNumber', 'ownerId'];
  return (
    <form className="vehicle-form" onSubmit={handleSubmit} noValidate>
      {error && <div className="form-error" role="alert" ref={errorSummary} tabIndex={-1}><Icon name="info" /><span>{error}</span></div>}
      <section className="form-band">
        <div><h2>Kayıt bilgileri</h2>
          <p>{editing ? initialVehicle.plate : 'Plakayı ve belge seri numarasını ruhsata göre girin.'}</p></div>
        <fieldset disabled={saving} className="form-grid">
          <legend className="sr-only">Kayıt bilgileri</legend>
          {fields.filter((field) => identity.includes(field.name)).map(renderField)}
        </fieldset>
      </section>
      <section className="form-band">
        <div><h2>Teknik bilgiler</h2><p>Kilometreyi aracın göstergesindeki güncel değere göre yazın.</p></div>
        <fieldset disabled={saving} className="form-grid">
          <legend className="sr-only">Teknik bilgiler</legend>
          {fields.filter((field) => !identity.includes(field.name)).map(renderField)}
        </fieldset>
      </section>
      <div className="form-footer"><span className="required-note">* Zorunlu alanlar</span><div className="button-row">
        <a className="button button-secondary" href={cancelHref}>Vazgeç</a>
        <button className="button button-primary action-button" type="submit" disabled={saving}>{saving ? <span className="spinner" /> : <Icon name="check" size={18} />}{saving ? 'Kaydediliyor…' : editing ? 'Değişiklikleri kaydet' : 'Aracı kaydet'}</button>
      </div></div>
    </form>
  );
}
