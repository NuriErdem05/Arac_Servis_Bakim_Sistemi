import { useRef, useState } from 'react';
import ConfirmDialog from '../components/ConfirmDialog';
import Icon from '../components/Icon';
import PageHeading from '../components/PageHeading';
import { changePassword, closeOwnAccount } from '../services/authService';
import { getSession, setSession } from '../services/authSession';
import { ROLE_LABELS } from '../utils/access';
import { MAX_PASSWORD_BYTES, MIN_PASSWORD_LENGTH, newPasswordError } from '../utils/password';

function responseMessage(error) {
  return Object.values(error.fieldErrors ?? {})[0] || error.message;
}

export default function ProfilePage({ user, onAccountClosed }) {
  const [pending, setPending] = useState('');
  const [passwordError, setPasswordError] = useState('');
  const [closeError, setCloseError] = useState('');
  const [notice, setNotice] = useState('');
  const [confirmClosure, setConfirmClosure] = useState(false);
  const closeForm = useRef(null);
  const inFlight = useRef(false);
  const busy = Boolean(pending);

  async function savePassword(event) {
    event.preventDefault();
    if (inFlight.current) return;
    const form = event.currentTarget;
    const fields = new FormData(form);
    const newPassword = fields.get('newPassword');
    const validationError = newPasswordError(newPassword, fields.get('confirmation'));
    setNotice('');
    setPasswordError(validationError);
    if (validationError) return;

    const token = getSession().token;
    inFlight.current = true;
    setPending('password');
    try {
      const result = await changePassword(fields.get('currentPassword'), newPassword);
      if (getSession().token === token) {
        setSession(result.token, result.user);
        form.reset();
        setNotice('Şifreniz güncellendi.');
      }
    } catch (error) {
      setPasswordError(responseMessage(error));
    } finally {
      inFlight.current = false;
      setPending('');
    }
  }

  function requestClosure(event) {
    event.preventDefault();
    if (inFlight.current) return;
    setCloseError('');
    setConfirmClosure(true);
  }

  async function closeAccount() {
    setConfirmClosure(false);
    if (inFlight.current) return;
    const fields = new FormData(closeForm.current);
    const token = getSession().token;
    inFlight.current = true;
    setPending('close');
    setCloseError('');
    try {
      await closeOwnAccount(fields.get('currentPassword'));
      if (getSession().token === token) onAccountClosed();
    } catch (error) {
      setCloseError(responseMessage(error));
    } finally {
      inFlight.current = false;
      setPending('');
    }
  }

  return (
    <section className="page-content">
      <PageHeading eyebrow={null} title="Profilim" />
      {notice && <div className="success-notice" role="status"><Icon name="check" />{notice}</div>}
      <div className="profile-grid">
        <section className="detail-panel profile-section" aria-labelledby="profile-info">
          <h2 id="profile-info">Hesap bilgileri</h2>
          <dl className="detail-specs profile-details">
            <div><dt>Hesap numarası</dt><dd>{user.accountNumber || '—'}</dd></div>
            <div><dt>Ad soyad</dt><dd>{user.fullName}</dd></div>
            <div><dt>E-posta</dt><dd>{user.email}</dd></div>
            <div><dt>Rol</dt><dd>{user.role === 'USER' ? 'Müşteri' : ROLE_LABELS[user.role]}</dd></div>
          </dl>
        </section>

        <section className="detail-panel profile-section" aria-labelledby="profile-password">
          <h2 id="profile-password">Şifre değiştir</h2>
          {passwordError && <p className="account-error" role="alert">{passwordError}</p>}
          <form className="profile-form" onSubmit={savePassword}>
            <div className="form-field">
              <label htmlFor="profile-current-password">Mevcut şifre</label>
              <input id="profile-current-password" name="currentPassword" type="password"
                autoComplete="current-password" maxLength={MAX_PASSWORD_BYTES} required disabled={busy} />
            </div>
            <div className="form-field">
              <label htmlFor="profile-new-password">Yeni şifre</label>
              <input id="profile-new-password" name="newPassword" type="password" autoComplete="new-password"
                minLength={MIN_PASSWORD_LENGTH} maxLength={MAX_PASSWORD_BYTES} aria-describedby="profile-password-rule"
                required disabled={busy} />
              <small id="profile-password-rule" className="field-hint">En az {MIN_PASSWORD_LENGTH} karakter kullanın.</small>
            </div>
            <div className="form-field">
              <label htmlFor="profile-password-confirmation">Yeni şifre tekrarı</label>
              <input id="profile-password-confirmation" name="confirmation" type="password" autoComplete="new-password"
                maxLength={MAX_PASSWORD_BYTES} required disabled={busy} />
            </div>
            <button type="submit" className="button button-primary" disabled={busy}>
              {pending === 'password' ? 'Kaydediliyor…' : 'Şifreyi güncelle'}
            </button>
          </form>
        </section>

        {user.role === 'USER' && (
          <section className="detail-panel profile-section profile-close" aria-labelledby="profile-close-title">
            <h2 id="profile-close-title">Hesabımı sil</h2>
            <p>Hesabınızı sildiğinizde oturumunuz kapanır. Geçmiş servis kayıtları saklanır.</p>
            {closeError && <p className="account-error" role="alert">{closeError}</p>}
            <form ref={closeForm} className="profile-form" onSubmit={requestClosure}>
              <div className="form-field">
                <label htmlFor="profile-close-password">Silme işlemi için mevcut şifre</label>
                <input id="profile-close-password" name="currentPassword" type="password" autoComplete="current-password"
                  maxLength={MAX_PASSWORD_BYTES} required disabled={busy} />
              </div>
              <button type="submit" className="button account-delete-button" disabled={busy}>
                {pending === 'close' ? 'Siliniyor…' : 'Hesabımı sil'}
              </button>
            </form>
          </section>
        )}
      </div>
      {confirmClosure && (
        <ConfirmDialog title="Hesabınız silinsin mi?"
          description="Oturumunuz kapanacak ve bu hesapla giriş yapamayacaksınız. Geçmiş servis kayıtları saklanacak."
          confirmLabel="Hesabımı sil" destructive
          onCancel={() => setConfirmClosure(false)} onConfirm={closeAccount} />
      )}
    </section>
  );
}
