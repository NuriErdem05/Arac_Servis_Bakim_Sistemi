import { useRef, useState } from 'react';
import AsyncState from '../components/AsyncState';
import ConfirmDialog from '../components/ConfirmDialog';
import Icon from '../components/Icon';
import PageHeading from '../components/PageHeading';
import TemporaryPasswordPanel from '../components/TemporaryPasswordPanel';
import { useResource } from '../hooks/useResource';
import { deleteAccount, getAccounts, renewTemporaryPassword } from '../services/accountService';
import { ROLE_LABELS } from '../utils/access';

function canSetTemporaryPassword(account) {
  return account.role !== 'ADMIN' && (account.mustChangePassword || account.passwordConfigured === false);
}

function passwordStatus(account) {
  if (account.passwordConfigured === false) return 'Şifre tanımlanmamış';
  if (account.mustChangePassword) return 'İlk giriş bekleniyor';
  return 'Hazır';
}

export default function AccountListPage() {
  const { data, loading, error, retry } = useResource(getAccounts);
  const [temporary, setTemporary] = useState(null);
  const [requestError, setRequestError] = useState('');
  const [notice, setNotice] = useState('');
  const [pending, setPending] = useState(null);
  const [confirmation, setConfirmation] = useState(null);
  const inFlight = useRef(false);

  async function runAction(action, account, operation) {
    if (inFlight.current) return;
    inFlight.current = true;
    setPending({ action, id: account.id });
    setTemporary(null);
    setRequestError('');
    setNotice('');
    try {
      await operation();
      retry();
    } catch (failure) {
      setRequestError(failure.message);
    } finally {
      inFlight.current = false;
      setPending(null);
    }
  }

  function renew(account) {
    void runAction('renew', account, async () => {
      setTemporary(await renewTemporaryPassword(account.id));
    });
  }

  function requestRenew(account) {
    if (account.mustChangePassword) {
      setConfirmation({ action: 'renew', account });
    } else {
      renew(account);
    }
  }

  function remove(account) {
    void runAction('delete', account, async () => {
      await deleteAccount(account.id);
      setNotice(account.fullName + ' hesabı silindi.');
    });
  }

  function isPending(action, id) {
    return pending?.action === action && pending.id === id;
  }

  const actionsDisabled = pending !== null || Boolean(temporary);
  const isDeletion = confirmation?.action === 'delete';

  return (
    <section className="page-content">
      <PageHeading eyebrow={null} title="Hesaplar">
        <a className="button button-primary" href="#/accounts/new"><Icon name="plus" size={18} />Yeni hesap</a>
      </PageHeading>
      {requestError && <p className="account-error" role="alert">{requestError}</p>}
      {notice && <div className="success-notice" role="status"><Icon name="check" />{notice}</div>}
      {temporary && <TemporaryPasswordPanel key={temporary.user.id} account={temporary} onDismiss={() => setTemporary(null)} />}
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : (
        data.length ? (
          <div className="records-panel">
            <div className="table-scroll" tabIndex={0} aria-label="Hesap listesi">
              <table className="data-table account-table">
                <caption className="sr-only">Hesap listesi</caption>
                <thead><tr><th scope="col">Hesap no</th><th scope="col">Ad soyad</th><th scope="col">E-posta</th><th scope="col">Rol</th><th scope="col">Durum</th><th scope="col">İşlem</th></tr></thead>
                <tbody>
                  {data.map((account) => (
                    <tr key={account.id}>
                      <td>{account.accountNumber || '—'}</td>
                      <td>{account.fullName}</td>
                      <td>{account.email}</td>
                      <td>{account.role === 'USER' ? 'Müşteri' : ROLE_LABELS[account.role]}</td>
                      <td>{passwordStatus(account)}</td>
                      <td>
                        {account.role === 'ADMIN' ? <span className="account-no-action" aria-label="İşlem yok">—</span> : (
                          <div className="button-row account-actions">
                            {canSetTemporaryPassword(account) && (
                              <button className="button button-secondary" type="button" onClick={() => requestRenew(account)} disabled={actionsDisabled}>
                                {isPending('renew', account.id) ? 'Oluşturuluyor…' : account.mustChangePassword ? 'Geçici şifreyi yenile' : 'Geçici şifre oluştur'}
                              </button>
                            )}
                            <button className="button account-delete-button" type="button" onClick={() => setConfirmation({ action: 'delete', account })} disabled={actionsDisabled}
                              aria-label={account.fullName + ' hesabını sil'}>
                              {isPending('delete', account.id) ? 'Siliniyor…' : 'Hesabı sil'}
                            </button>
                          </div>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        ) : <div className="empty-state"><h2>Hesap bulunmuyor</h2></div>
      )}
      {confirmation && (
        <ConfirmDialog
          title={isDeletion ? 'Hesap silinsin mi?' : 'Geçici şifre yenilensin mi?'}
          subject={`${confirmation.account.fullName} · ${confirmation.account.email}`}
          description={isDeletion
            ? 'Hesabın oturumu kapanacak. Araç, randevu ve bakım kayıtları saklanacak.'
            : 'Yeni bir geçici şifre oluşturulacak ve önceki şifre geçersiz olacak.'}
          confirmLabel={isDeletion ? 'Hesabı sil' : 'Şifreyi yenile'}
          destructive={isDeletion}
          onCancel={() => setConfirmation(null)}
          onConfirm={() => {
            setConfirmation(null);
            if (isDeletion) remove(confirmation.account);
            else renew(confirmation.account);
          }}
        />
      )}
    </section>
  );
}
