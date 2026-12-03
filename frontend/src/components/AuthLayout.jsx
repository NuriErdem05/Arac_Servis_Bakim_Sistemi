import DeveloperCredit from './DeveloperCredit';

export default function AuthLayout({ title, children }) {
  return (
    <div className="auth-layout">
      <main className="login-layout">
        <section className="login-group" aria-labelledby="page-title">
          <div className="login-brand">
            <img src={import.meta.env.BASE_URL + 'car-repair-shop.png'} className="brand-logo" alt="" width="48" height="48" />
            <p className="login-system-name">Araç Servis ve Bakım Yönetim Sistemi</p>
          </div>
          <div className="login-panel">
            <h1 id="page-title" tabIndex={-1}>{title}</h1>
            {children}
          </div>
        </section>
      </main>
      <footer className="login-footer"><DeveloperCredit /></footer>
    </div>
  );
}
