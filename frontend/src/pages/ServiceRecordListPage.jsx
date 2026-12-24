import { useState } from 'react';
import { getServiceRecords } from '../services/serviceRecordService';
import { useResource } from '../hooks/useResource';
import { serviceRecordLabel, SERVICE_LABELS } from '../utils/service';
import { displayDay } from '../utils/appointment';
import { formatPlate, normalizePlate } from '../utils/vehicle';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';
import { ListRow, SearchBox } from '../components/Workspace';
import ActionButton from '../components/ActionButton';
import { RecordDetails } from './ServiceRecordDetailPage';

export default function ServiceRecordListPage({ onNotice }) {
  const { data, loading, error, retry } = useResource(getServiceRecords);
  const [search, setSearch] = useState('');
  const [type, setType] = useState('');
  const [id, setId] = useState(null);
  const rows = (data || []).filter((item) => (!type || item.serviceType === type)
    && normalizePlate(item.plate).includes(normalizePlate(search)))
    .sort((a, b) => b.serviceDate.localeCompare(a.serviceDate) || b.id - a.id);
  const selected = rows.find((item) => item.id === id) || rows[0];
  return <section className="page-content">
    <PageHeading title="Servis kayıtları">
      <ActionButton tone="primary" icon="plus" href="#/service-records/new">Servis kaydı oluştur</ActionButton>
    </PageHeading>
    <div className="tools record-tools">
      <SearchBox id="record-search" value={search} onChange={setSearch} />
      <select id="record-type" aria-label="İşlem türü" value={type} onChange={(event) => setType(event.target.value)}>
        <option value="">Tüm işlemler</option>
        {Object.entries(SERVICE_LABELS).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
      </select>
    </div>
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : selected ?
      <div className="panes">
        <div className="pane-list">
          {rows.map((item) => <ListRow key={item.id} active={selected === item} onClick={() => setId(item.id)}>
            <span className="row-title"><strong>{formatPlate(item.plate)}</strong>
              <small>{serviceRecordLabel(item)}{item.description && ' · ' + item.description}</small></span>
            <small>{displayDay(item.serviceDate, 'medium')}</small>
          </ListRow>)}
        </div>
        <RecordDetails key={selected.id} item={selected} preview onDeleted={() => {
          setId(null);
          onNotice('Servis kaydı silindi.');
          retry();
        }} />
      </div> : <div className="empty-state"><h2>Servis kaydı bulunmuyor</h2>
        {!!data?.length && <ActionButton icon="refresh" onClick={() => { setSearch(''); setType(''); }}>Filtreleri temizle</ActionButton>}
      </div>}
  </section>;
}
