import { useState } from 'react';
import { Facts } from './Workspace';
import Icon from './Icon';
import { ROLE_LABELS } from '../utils/access';
import ActionButton from './ActionButton';

export default function TemporaryPasswordPanel({ account, onDismiss }) {
  const [show, setShow] = useState(false);
  const { user } = account;
  const [copied, setCopied] = useState('');

  async function copyPassword() {
    try {
      await navigator.clipboard.writeText(account.temporaryPassword);
      setCopied('Geçici şifre kopyalandı.');
    } catch {
      document.getElementById('temporary-password')?.select();
      setCopied('Seçili şifreyi kopyalayabilirsiniz.');
    }
  }

  return <section className="split-layout temp-pass" aria-labelledby="temporary-password-title">
    <div>
      <p className="ready"><Icon name="check" /> Geçici şifre oluşturuldu</p>
      <h2>{user.fullName}</h2>
      <p>{user.email}</p>
      <Facts rows={[['Hesap no', user.accountNumber], ['Rol', ROLE_LABELS[user.role]]]} />
    </div>
    <div>
      <h2 id="temporary-password-title">Geçici şifre</h2>
      <p>Bu şifreyi hesap sahibine iletin. İlk girişte kendi şifresini belirlemesi gerekecek.</p>
      <div className="form-field login-password">
        <input id="temporary-password" aria-label="Geçici şifre" type={show ? 'text' : 'password'}
          readOnly value={account.temporaryPassword} autoComplete="off" spellCheck={false} />
        <button className="login-password-toggle" type="button" onClick={() => setShow(!show)}
          aria-label={show ? 'Şifreyi gizle' : 'Şifreyi göster'}><Icon name={show ? 'eye-off' : 'eye'} /></button>
      </div>
      {copied && <p role="status">{copied}</p>}
      <div className="button-row inline-actions">
        <ActionButton tone="primary" icon="copy" onClick={copyPassword}>Şifreyi kopyala</ActionButton>
        <ActionButton icon="check" onClick={onDismiss}>Tamam</ActionButton>
      </div>
    </div>
  </section>;
}
