import { useState } from 'react';
import ActionButton from './ActionButton';
import ConfirmDialog from './ConfirmDialog';

export default function DeleteAction({ label, title, subject, description, remove, onDeleted }) {
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function confirm() {
    setConfirming(false);
    setError('');
    setBusy(true);
    try {
      await remove();
      onDeleted();
    } catch (failure) {
      setError(failure.message || 'Kayıt silinemedi.');
    } finally {
      setBusy(false);
    }
  }

  return <>
    <ActionButton tone="danger" icon="trash" disabled={busy} onClick={() => setConfirming(true)}>
      {busy ? 'Siliniyor…' : label}
    </ActionButton>
    {confirming && <ConfirmDialog destructive title={title} subject={subject} description={description}
      confirmLabel={label} onCancel={() => setConfirming(false)} onConfirm={confirm} />}
    {error && <div className="form-error" role="alert">{error}</div>}
  </>;
}
