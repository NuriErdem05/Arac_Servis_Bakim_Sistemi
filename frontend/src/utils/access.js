export const ROLE_LABELS = {
  ADMIN: 'Yönetici',
  STAFF: 'Personel',
  USER: 'Müşteri',
};

const navigation = {
  ADMIN: [
    ['/dashboard', 'Genel bakış', ['dashboard']],
    ['/service/vehicles', 'Servis araçları', ['list', 'detail', 'edit', 'history', 'create']],
    ['/appointments', 'Randevular', ['appointments', 'appointment-create', 'appointment-detail']],
    ['/service-records', 'Servis kayıtları', ['records', 'record-create', 'record-detail', 'record-edit']],
    ['/appointments/calendar', 'Randevu takvimi', ['appointment-calendar']],
    ['/reports', 'Servis özetleri', ['reports']],
    ['/accounts', 'Hesaplar', ['accounts', 'account-create']],
  ],
  STAFF: [
    ['/appointments', 'Randevular', ['appointments', 'appointment-create', 'appointment-detail']],
    ['/service-records', 'Servis kayıtları', ['records', 'record-create', 'record-detail', 'record-edit']],
    ['/appointments/calendar', 'Randevu takvimi', ['appointment-calendar']],
    ['/service/vehicles', 'Araçlar', ['list', 'detail', 'create', 'history']],
  ],
  USER: [
    ['/vehicles', 'Araçlarım', ['list', 'detail', 'edit', 'create']],
    ['/appointments', 'Randevularım', ['appointments', 'appointment-create', 'appointment-detail']],
    ['/service-records', 'Servis kayıtlarım', ['records', 'history']],
  ],
};

export function getNavigation(role) {
  return navigation[role];
}

export function getHomePath(role) {
  return getNavigation(role)[0][0];
}

export function canOpenRoute(role, { page, scope }) {
  if (page === 'not-found' || page === 'profile') return true;
  if (['list', 'detail', 'edit', 'history'].includes(page)) {
    const allowedScope = role === 'USER' ? 'owner' : 'service';
    if (scope !== allowedScope) return false;
  }
  if (page === 'create') {
    return scope === (role === 'USER' ? 'owner' : 'service');
  }
  return getNavigation(role).some(([, , pages]) => pages.includes(page));
}
