import Icon from './Icon';
import DeveloperCredit from './DeveloperCredit';
import { getHomePath, getNavigation, ROLE_LABELS } from '../utils/access';

export default function AppShell({ page, user, onLogout, children }) {
  const links = getNavigation(user.role);
  return (
    <div className="service-layout">
      <a className="skip-link" href="#main-content" onClick={(event) => {
        event.preventDefault();
        document.getElementById('main-content')?.focus();
      }}>İçeriğe geç</a>
      <header className="service-header">
        <div className="service-header-inner">
          <a className="service-brand" href={'#' + getHomePath(user.role)} aria-label="Araç Servis ana sayfa">
            <span className="brand-mark">
              <img src={import.meta.env.BASE_URL + 'car-repair-shop.png'} className="brand-logo" alt="" width="28" height="28" />
            </span>
            <span className="brand-copy"><strong>Araç Servis ve Bakım Yönetim Sistemi</strong></span>
          </a>
          <div className="service-account">
            <span className="service-account-identity">
              <strong>{user.fullName}</strong>
              <small>{ROLE_LABELS[user.role]}</small>
            </span>
            <div className="service-account-actions">
              <a className="service-profile-link" href="#/profile" aria-current={page === 'profile' ? 'page' : undefined}>
                <Icon name="user" size={16} /> Profilim
              </a>
              <button type="button" onClick={onLogout}>Çıkış yap</button>
            </div>
          </div>
          <nav className="service-nav" aria-label="Ana menü">
            {links.map(([path, label, pages]) => <a key={path} href={'#' + path} className={pages.includes(page) ? 'active' : ''} aria-current={pages.includes(page) ? 'page' : undefined}>{label}</a>)}
          </nav>
        </div>
      </header>
      <main id="main-content" className="main-content" tabIndex={-1}>{children}</main>
      <footer className="service-footer">
        <span>Araç Servis ve Bakım Yönetim Sistemi</span>
        <DeveloperCredit />
      </footer>
    </div>
  );
}
