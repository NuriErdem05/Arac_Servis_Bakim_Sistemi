import { useRef, useState } from 'react';
import { Initials, MoreActions, SearchBox, Tabs } from '../components/Workspace';
import AsyncState from '../components/AsyncState';
import ConfirmDialog from '../components/ConfirmDialog';
import ActionButton from '../components/ActionButton';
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
  const [role, setRole] = useState('');
  const [query, setQuery] = useState('');
  const rows = (data || []).filter((item) => (!role || item.role === role) &&
    (item.fullName.toLocaleLowerCase('tr-TR').includes(query.trim().toLocaleLowerCase('tr-TR'))
      || item.email.toLowerCase().includes(query.trim().toLowerCase())));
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
      <PageHeading title="Hesaplar">
        <ActionButton tone="primary" icon="plus" href="#/accounts/new">Yeni hesap</ActionButton>
      </PageHeading>
      {requestError && <p className="account-error" role="alert">{requestError}</p>}
      {notice && <div className="success-notice" role="status"><Icon name="check" />{notice}</div>}
      {temporary && <TemporaryPasswordPanel key={temporary.user.id} account={temporary} onDismiss={() => setTemporary(null)} />}
      <div className="account-filters">
        <Tabs options={[[ '', 'Tümü'], ['ADMIN', 'Yöneticiler'], ['STAFF', 'Personel'], ['USER', 'Müşteriler']]}
          label="Hesap türü" value={role} onChange={setRole} />
        <SearchBox label="Ad veya e-posta ara" value={query} onChange={setQuery} />
      </div>
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : (
        rows.length ? (
          <div className="directory">
            <div>
              <table className="account-list">
                <caption className="sr-only">Hesap listesi</caption>
                <thead><tr><th scope="col">Hesap no</th><th scope="col">Ad soyad</th><th scope="col">E-posta</th><th scope="col">Rol</th><th scope="col">Durum</th><th scope="col">İşlem</th></tr></thead>
                <tbody>
                  {rows.map((account) => (
                    <tr key={account.id}>
                      <td>{account.accountNumber || '—'}</td>
                      <td><Initials name={account.fullName} />{account.fullName}</td>
                      <td>{account.email}</td>
                      <td>{account.role === 'USER' ? 'Müşteri' : ROLE_LABELS[account.role]}</td>
                      <td><span className={passwordStatus(account) === 'Hazır' ? 'state ready' : 'state waiting'}>{passwordStatus(account)}</span></td>
                      <td>
                        {account.role === 'ADMIN' ? <span className="account-no-action" aria-label="İşlem yok">—</span> : (
                          <MoreActions label={account.fullName + ' işlemleri'} disabled={actionsDisabled}>
                            {canSetTemporaryPassword(account) && (
                              <ActionButton icon="lock" onClick={() => requestRenew(account)} disabled={actionsDisabled}>
                                {isPending('renew', account.id) ? 'Oluşturuluyor…' : account.mustChangePassword ? 'Geçici şifreyi yenile' : 'Geçici şifre oluştur'}
                              </ActionButton>
                            )}
                            <ActionButton tone="danger" icon="trash" onClick={() => setConfirmation({ action: 'delete', account })}
                              disabled={actionsDisabled} aria-label={account.fullName + ' hesabını sil'}>
                              {isPending('delete', account.id) ? 'Siliniyor…' : 'Hesabı sil'}
                            </ActionButton>
                          </MoreActions>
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
