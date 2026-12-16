import { useRef, useState } from 'react';
import { displayDay } from '../utils/appointment';
import Icon from './Icon';
import ActionButton from './ActionButton';

export default function EntryForm({ initialValues, fields, validate, onSave, onValuesChange, submitLabel = 'Kaydet', children, layout, cancelHref }) {
  const [values, setValues] = useState(initialValues);
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const inFlight = useRef(false);
  const summary = useRef(null);
  const definitions = typeof fields === 'function' ? fields(values) : fields;
  async function submit(event) {
    event.preventDefault();
    if (inFlight.current) return;
    const invalid = validate(values);
    setErrors(invalid);
    setError('');
    if (Object.keys(invalid).length) {
      document.getElementById('entry-' + Object.keys(invalid)[0])?.focus();
      return;
    }
    inFlight.current = true;
    setSaving(true);
    try { await onSave(values); }
    catch (failure) {
      setError(failure.message || 'İşlem tamamlanamadı.');
      setErrors(failure.fieldErrors || {});
      requestAnimationFrame(() => summary.current?.focus());
    } finally { inFlight.current = false; setSaving(false); }
  }
  function change(event) {
    const { name, value } = event.target;
    setValues((old) => {
      const next = { ...old, [name]: value };
      return onValuesChange ? onValuesChange(next, name) : next;
    });
    setErrors((old) => ({ ...old, [name]: '' }));
  }
  function renderField(field) {
    const id = 'entry-' + field.name;
    const common = { id, name: field.name, value: field.value ?? values[field.name] ?? '', onChange: change, required: !field.optional, 'aria-invalid': Boolean(errors[field.name]), 'aria-describedby': errors[field.name] ? id + '-error' : field.hint ? id + '-hint' : undefined, readOnly: field.readOnly };
    return <div className={'form-field' + (field.wide ? ' field-wide' : '')} key={field.name}>
      <label htmlFor={field.type === 'choices' ? undefined : id}>{field.label}
        {!field.readOnly && (field.optional ? <span className="optional">İsteğe bağlı</span> : <span className="required-mark" aria-hidden="true">*</span>)}
      </label>
      {field.type === 'choices' ? <Choices field={field} common={common} /> :
        field.type === 'select' ? <select {...common}>
          <option value="">{field.placeholder || 'Seçin'}</option>
          {field.options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
        </select> : field.type === 'textarea' ? <textarea {...common} rows={4} maxLength={field.maxLength} /> :
          <input {...common} type={field.type || 'text'} min={field.min} max={field.max} step={field.step}
            maxLength={field.maxLength} placeholder={field.placeholder} />}
      {field.hint && <small className="field-hint" id={id + '-hint'}>{field.hint}</small>}
      {errors[field.name] && <small className="field-error" id={id + '-error'}>{errors[field.name]}</small>}
    </div>;
  }

  function fieldset(items, title) {
    return <fieldset className="form-grid" disabled={saving}>
      <legend className="sr-only">{title || 'Kayıt bilgileri'}</legend>
      {items.map(renderField)}
    </fieldset>;
  }

  const actions = <div className="form-footer">
    {values.appointmentDateTime ? <strong>{displayDay(values.day, 'medium')} · {values.appointmentDateTime.slice(11, 16)}</strong>
      : <span className="required-note">* Zorunlu alanlar</span>}
    <div className="button-row">
      {cancelHref && <ActionButton href={cancelHref}>Vazgeç</ActionButton>}
      <ActionButton tone="primary" icon="check" type="submit" disabled={saving}>{saving ? 'Kaydediliyor…' : submitLabel}</ActionButton>
    </div>
  </div>;

  return <form className="vehicle-form" onSubmit={submit} noValidate>
    {children && <div className="form-section-heading">{children}</div>}
    {error && <div className="form-error" role="alert" ref={summary} tabIndex={-1}>{error}</div>}
    {layout ? <div className="split-layout">
      <section>
        <h2>{layout.left}</h2>
        {fieldset(definitions.filter((item) => layout.names.includes(item.name)), layout.left)}
      </section>
      <section>
        <h2>{layout.right}</h2>
        {fieldset(definitions.filter((item) => !layout.names.includes(item.name)), layout.right)}
        {actions}
      </section>
    </div> : <>{fieldset(definitions)}{actions}</>}
  </form>;
}

function Choices({ field, common }) {
  const days = field.name === 'day';
  const count = field.options.length;
  const selected = field.options.findIndex((option) => option.value === common.value);
  const offset = Math.floor(Math.max(0, selected) / 5) * 5;
  function changePage(index) {
    common.onChange({ target: { name: field.name, value: field.options[index].value } });
  }
  const options = days ? field.options.slice(offset, offset + 5) : field.options;
  return <>
    {days && count > 5 && <div className="choice-switch">
      <button type="button" aria-label="Önceki tarihler" disabled={!offset}
        onClick={() => changePage(offset - 5)}><Icon name="previous" size={16} /></button>
      <button type="button" aria-label="Sonraki tarihler" disabled={offset + 5 >= count}
        onClick={() => changePage(offset + 5)}><Icon name="next" size={16} /></button>
    </div>}
    <div id={common.id} tabIndex={-1} role="radiogroup" aria-label={field.label}
      className={days ? 'choice-grid days' : 'choice-grid'} aria-describedby={common['aria-describedby']}>
      {!options.length && <small>{field.placeholder}</small>}
      {options.map(({ value, label }) => <label key={value}>
        <input type="radio" name={field.name} value={value} onChange={common.onChange} checked={common.value === value} />
        <strong>{label}</strong>
        {days && <small>{new Date(value + 'T12:00:00').toLocaleDateString('tr-TR', { weekday: 'short' })}</small>}
      </label>)}
    </div>
  </>;
}
