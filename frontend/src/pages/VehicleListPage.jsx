import { useCallback, useState } from 'react';
import { useResource } from '../hooks/useResource';
import { getAssignedVehicleIds } from '../services/appointmentService';
import { getStaffCatalog, getVehicles } from '../services/vehicleService';
import { filterVehicles, formatNumber, formatPlate } from '../utils/vehicle';
import { ListRow, SearchBox, Tabs } from '../components/Workspace';
import AsyncState from '../components/AsyncState';
import ActionButton from '../components/ActionButton';
import PageHeading from '../components/PageHeading';
import VehicleDetailPage from './VehicleDetailPage';

const views = [['all', 'Tümü'], ['assigned', 'Bana atananlar'], ['own', 'Kendi araçlarım']];

function AssignedVehicles({ rows, staffId, empty }) {
  const load = useCallback((signal) => getAssignedVehicleIds(staffId, signal), [staffId]);
  const { data, loading, error, retry } = useResource(load);
  if (loading || error) return <AsyncState loading={loading} error={error} retry={retry} />;
  const assigned = rows.filter((vehicle) => data.has(vehicle.id));
  return <VehiclePanes rows={assigned} scope="service" isStaff empty={empty} />;
}

function VehiclePanes({ rows, scope, isStaff, empty }) {
  const [id, setId] = useState(null);
  const selected = rows.find((item) => item.id === id) || rows[0];
  if (!selected) return empty;

  return <div className="panes">
    <div className="pane-list" role="group" aria-label="Araç seç">
      {rows.map((item) => <ListRow key={item.id} active={selected === item} onClick={() => setId(item.id)}>
        <span className="row-title"><strong>{formatPlate(item.plate)}</strong>
          <small>{item.brand} {item.model}{item.modelYear && ' · ' + item.modelYear}</small></span>
        {item.currentMileage != null && <small>{formatNumber(item.currentMileage)} km</small>}
      </ListRow>)}
    </div>
    <VehicleDetailPage key={selected.id} scope={scope} id={selected.id} isStaff={isStaff} previewItem={selected} />
  </div>;
}

export default function VehicleListPage({ scope = 'owner', user }) {
  const service = scope === 'service';
  const isStaff = user.role === 'STAFF';
  const { data, loading, error, retry } = useResource(isStaff ? getStaffCatalog : getVehicles);
  const [search, setSearch] = useState('');
  const [brand, setBrand] = useState('');
  const [sort, setSort] = useState('newest');
  const [view, setView] = useState('all');
  const vehicles = data || [];
  const title = isStaff ? 'Araçlar' : service ? 'Servis araçları' : 'Araçlarım';
  const rows = filterVehicles(vehicles, search, brand, sort)
    .filter((item) => view !== 'own' || item.own);
  const brands = [...new Set(vehicles.map((item) => item.brand))].sort((a, b) => a.localeCompare(b, 'tr'));
  const empty = <div className="empty-state">
    <h2>{!vehicles.length ? 'Kayıtlı araç bulunmuyor'
      : search || brand ? 'Aradığınız araç bulunamadı'
        : view === 'own' ? 'Adınıza kayıtlı araç bulunmuyor' : 'Size atanmış randevusu olan araç bulunmuyor'}</h2>
    {!!vehicles.length && <ActionButton icon="refresh" onClick={() => { setSearch(''); setView('all'); setBrand(''); }}>Filtreleri temizle</ActionButton>}
  </div>;

  return <section className="page-content vehicle-list">
    <PageHeading title={title}>
      <ActionButton tone="primary" icon="plus" href={service ? '#/service/vehicles/new' : '#/vehicles/new'}>Araç ekle</ActionButton>
    </PageHeading>
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : !vehicles.length ? empty : <>
      {vehicles.length > 1 && <div className="tools vehicle-tools">
        <SearchBox id="plate-search" value={search} onChange={setSearch} />
        <select id="brand-filter" aria-label="Markaya göre filtrele" value={brand} onChange={(event) => setBrand(event.target.value)}>
          <option value="">Tüm markalar</option>
          {brands.map((name) => <option key={name}>{name}</option>)}
        </select>
        <select id="sort-order" aria-label="Araçları sırala" value={sort} onChange={(event) => setSort(event.target.value)}>
          <option value="newest">Son eklenen</option>
          <option value="plate">Plaka A–Z</option>
          <option value="mileage">Artan kilometre</option>
        </select>
      </div>}
      {isStaff && <Tabs options={views} value={view} onChange={setView} label="Araç filtreleri" />}
      {isStaff && view === 'assigned'
        ? <AssignedVehicles rows={rows} staffId={user.id} empty={empty} />
        : <VehiclePanes rows={rows} scope={scope} isStaff={isStaff} empty={empty} />}
    </>}
  </section>;
}
