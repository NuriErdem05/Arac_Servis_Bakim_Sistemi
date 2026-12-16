import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { displayDay, localDate } from '../utils/appointment';
import Icon from './Icon';

export function SearchBox({ value, onChange, label = 'Plaka ara', id }) {
  return <div className="finder">
    <Icon name="search" />
    <input id={id} type="search" aria-label={label} placeholder={label} value={value} onChange={(event) => onChange(event.target.value)} />
  </div>;
}

export function DayPicker({ value, onChange, allowAll = false }) {
  function move(delta) {
    const next = new Date((value || localDate()) + 'T12:00:00');
    next.setDate(next.getDate() + delta);
    onChange(localDate(next));
  }
  return <div className="day-picker">
    <button type="button" aria-label="Önceki gün" onClick={() => move(-1)}><Icon name="previous" /></button>
    <label>
      <Icon name="calendar" />{value ? displayDay(value, 'full') : 'Tüm tarihler'}
      <input type="date" aria-label="Tarih" value={value} onChange={(event) => {
        if (event.target.value || allowAll) onChange(event.target.value);
      }} />
    </label>
    <button type="button" aria-label="Sonraki gün" onClick={() => move(1)}><Icon name="next" /></button>
  </div>;
}

export function Tabs({ options, value, onChange, label }) {
  return <div className="rule-tabs" role="group" aria-label={label}>
    {options.map(([key, text]) => <button key={key} type="button" aria-pressed={value === key}
      onClick={() => onChange(key)}>{text}</button>)}
  </div>;
}

export function ListRow({ active, onClick, children }) {
  const row = useRef(null);
  useLayoutEffect(() => {
    if (!active) return;
    const node = row.current;
    const list = node.parentElement;
    const bounds = node.getBoundingClientRect();
    const frame = list.getBoundingClientRect();
    if (bounds.top < frame.top) list.scrollTop -= frame.top - bounds.top;
    else if (bounds.bottom > frame.bottom) list.scrollTop += bounds.bottom - frame.bottom;
  }, [active]);

  return <button ref={row} className="pane-row" type="button" aria-pressed={active} onClick={onClick}>
    {children}
    <Icon name="next" size={17} />
  </button>;
}

export function Facts({ rows }) {
  return <dl className="facts">{rows.map(([label, value, icon]) =>
    <div key={label}><dt>{icon && <Icon name={icon} />}{label}</dt><dd>{value ?? '—'}</dd></div>)}</dl>;
}

export function MoreActions({ label = 'Diğer işlemler', children, disabled }) {
  const ref = useRef(null);
  const [open, setOpen] = useState(false);
  useEffect(() => {
    if (!open) return;
    function close(event) {
      if (!ref.current?.contains(event.target)) setOpen(false);
    }
    document.addEventListener('pointerdown', close);
    return () => document.removeEventListener('pointerdown', close);
  }, [open]);
  return <div className="more-actions" ref={ref}
    onBlur={(event) => { if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false); }}
    onKeyDown={(event) => {
      if (event.key === 'Escape') {
        setOpen(false);
        ref.current.firstChild.focus();
      }
    }}>
    <button type="button" aria-expanded={open} aria-label={label} disabled={disabled}
      onClick={() => setOpen(!open)}><Icon name="more" /></button>
    {open && <div className="more-items" onClick={() => setOpen(false)}>{children}</div>}
  </div>;
}

export function Initials({ name }) {
  const parts = name.trim().split(/\s+/);
  return <span className="initials" aria-hidden="true">
    {(parts[0][0] + (parts.length > 1 ? parts.at(-1)[0] : '')).toLocaleUpperCase('tr-TR')}
  </span>;
}
