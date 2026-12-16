import { useRef, useState } from 'react';
import ActionButton from '../components/ActionButton';
import Icon from '../components/Icon';
import PageHeading from '../components/PageHeading';
import TemporaryPasswordPanel from '../components/TemporaryPasswordPanel';
import { createAccount } from '../services/accountService';

export default function AccountCreatePage({ onDone }) {
  const [busy, setBusy] = useState(false);
  const [temporary, setTemporary] = useState(null);
  const [error, setError] = useState('');
  const requestInFlight = useRef(false);

  async function submit(event) {
    event.preventDefault();
    if (requestInFlight.current) return;
    const form = new FormData(event.currentTarget);
    requestInFlight.current = true;
    setBusy(true);
    setError('');
    try {
      setTemporary(await createAccount({ fullName: form.get('fullName').trim(),
        email: form.get('email').trim(), role: form.get('role') }));
    } catch (failure) {
      setError(Object.values(failure.fieldErrors ?? {})[0] || failure.message);
    } finally {
      requestInFlight.current = false;
      setBusy(false);
    }
  }

  return (
    <section className="page-content">
      {!temporary && <a className="back-link" href="#/accounts"><Icon name="back" size={17} />Hesaplara dön</a>}
      <PageHeading title="Yeni hesap" />
      {temporary ? <TemporaryPasswordPanel account={temporary} onDismiss={onDone} /> : (
        <div className="split-layout">
          <section><h2>Hesap bilgileri</h2>
            <p>Hesap açıldığında sistem geçici bir şifre oluşturur. Kullanıcı ilk girişte kendi şifresini belirler.</p>
          </section>
          <form className="vehicle-form account-create-form" onSubmit={submit}>
            {error && <p className="account-error" role="alert">{error}</p>}
            <fieldset className="form-grid" disabled={busy}>
              <legend className="sr-only">Hesap bilgileri</legend>
              <div className="form-field">
                <label htmlFor="account-name">Ad soyad</label>
                <input id="account-name" name="fullName" autoComplete="off" maxLength={150} required />
              </div>
              <div className="form-field">
                <label htmlFor="account-email">E-posta adresi</label>
                <input id="account-email" name="email" type="email" autoComplete="off" maxLength={254} required />
              </div>
              <div className="form-field">
                <span>Hesap türü</span>
                <div className="choice-grid roles" role="radiogroup" aria-label="Hesap türü">
                  <label><input type="radio" name="role" value="USER" defaultChecked /><Icon name="user" /> Müşteri</label>
                  <label><input type="radio" name="role" value="STAFF" /><Icon name="users" /> Personel</label>
                </div>
              </div>
            </fieldset>
            <div className="button-row inline-actions">
              <ActionButton href="#/accounts">Vazgeç</ActionButton>
              <ActionButton type="submit" tone="primary" icon="plus" disabled={busy}>{busy ? 'Oluşturuluyor…' : 'Hesabı oluştur'}</ActionButton>
            </div>
          </form>
        </div>
      )}
    </section>
  );
}
