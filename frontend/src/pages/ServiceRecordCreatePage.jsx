import { useCallback, useState } from 'react';
import Icon from '../components/Icon';
import VehicleLookup from '../components/VehicleLookup';
import { useResource } from '../hooks/useResource';
import { useRecordAppointment } from '../hooks/useRecordAppointment';
import { getServiceVehicles } from '../services/vehicleService';
import { getScopedAppointments } from '../services/appointmentService';
import { getCalendarStaff } from '../services/calendarService';
import { staffOptions } from '../utils/account';
import { createServiceRecord, getServiceRecord, updateServiceRecord } from '../services/serviceRecordService';
import { localDate } from '../utils/service';
import { formatDate } from '../utils/appointment';
import { formatNumber, formatPlate } from '../utils/vehicle';
import AsyncState from '../components/AsyncState';
import PageHeading from '../components/PageHeading';
import EntryForm from '../components/EntryForm';

function earliestServiceDate(appointment) {
  return (appointment?.arrivedAt ?? appointment?.appointmentDateTime)?.slice(0, 10);
}

const serviceTypes = [
  { value: 'PERIODIC_MAINTENANCE', label: 'Periyodik bakım' },
  { value: 'MAINTENANCE', label: 'Diğer bakım' },
  { value: 'REPAIR', label: 'Onarım' },
];

async function loadOptions(user, recordId, signal) {
  if (recordId) return { record: await getServiceRecord(recordId, signal), appointments: [], vehicles: [], staff: [] };
  const isStaff = user.role === 'STAFF';
  const [vehicles, appointments, staff] = await Promise.all([
    getServiceVehicles(signal),
    getScopedAppointments(user, signal),
    isStaff ? [] : getCalendarStaff(signal),
  ]);
  return {
    vehicles, staff,
    appointments: appointments.filter((item) => item.status === 'CONFIRMED' && item.assignedStaffId
      && earliestServiceDate(item) <= localDate()
      && (!isStaff || item.assignedStaffId === user.id)),
  };
}

export default function ServiceRecordCreatePage({ query, recordId, onSaved, user }) {
  const isStaff = user.role === 'STAFF';
  const backPath = recordId ? '/service-records/' + recordId : '/service-records';
  const load = useCallback((signal) => loadOptions(user, recordId, signal), [user, recordId]);
  const { data, loading, error, retry } = useResource(load);
  const [found, setFound] = useState(null);
  const record = data?.record;
  const linkedAppointment = useRecordAppointment(record);
  const allVehicles = data?.vehicles ?? [];
  const vehicles = found ? [found, ...allVehicles.filter((item) => item.id !== found.id)] : allVehicles;
  const appointments = data?.appointments ?? [];
  const getVehicle = (id) => vehicles.find((item) => String(item.id) === id);
  const getAppointment = (id) => appointments.find((item) => String(item.id) === id);

  function validate(values) {
    const errors = {};
    const vehicle = getVehicle(values.vehicleId);
    const appointment = getAppointment(values.appointmentId);
    if (!record && !vehicle) errors.vehicleId = 'Kayıtlı bir araç seçin.';
    if (!record && values.appointmentId && (!appointment || String(appointment.vehicleId) !== values.vehicleId)) {
      errors.appointmentId = 'Bu araca ait onaylı bir randevu seçin.';
    }
    if (!record && !isStaff && !appointment && !data.staff.some((member) => String(member.id) === values.performedById)) {
      errors.performedById = 'İşlemi yapan personeli seçin.';
    }
    if (!serviceTypes.some(({ value }) => value === values.serviceType)) errors.serviceType = 'İşlem türünü seçin.';
    if (!/^\d{4}-\d{2}-\d{2}$/.test(values.serviceDate) || values.serviceDate > localDate()) errors.serviceDate = 'Bugün veya geçmiş bir işlem tarihi seçin.';
    if (appointment && values.serviceDate < earliestServiceDate(appointment)) errors.serviceDate = 'İşlem tarihi randevu gününden önce olamaz.';
    const mileage = Number(values.mileage);
    if (!values.mileage.trim() || !Number.isSafeInteger(mileage) || mileage < 0 || mileage > 2147483647) {
      errors.mileage = 'Geçerli bir kilometre değeri girin. Sıfır veya pozitif tam sayı kullanın.';
    } else if (!record && values.serviceDate === localDate() && vehicle && mileage < vehicle.currentMileage) {
      errors.mileage = `Bugünkü işlem kilometresi ${formatNumber(vehicle.currentMileage)} km değerinden düşük olamaz.`;
    }
    if (!values.description.trim()) errors.description = 'Yapılan işlemi açıklayın.';
    else if (values.description.length > 2000) errors.description = 'Açıklama en fazla 2000 karakter olabilir.';
    if (values.replacedParts.length > 2000) errors.replacedParts = 'Parça bilgisi en fazla 2000 karakter olabilir.';
    if (!/^\d{1,10}([.,]\d{1,2})?$/.test(values.cost.trim())) errors.cost = 'Negatif olmayan, en fazla 2 ondalıklı bir maliyet girin.';
    return errors;
  }

  async function save(values) {
    const appointment = getAppointment(values.appointmentId);
    const periodicMaintenance = values.serviceType === 'PERIODIC_MAINTENANCE';
    const body = {
      vehicleId: record?.vehicleId ?? Number(values.vehicleId),
      appointmentId: record ? record.appointmentId : appointment?.id ?? null,
      performedById: record?.performedById ?? (isStaff ? user.id : Number(appointment?.assignedStaffId ?? values.performedById)),
      serviceType: periodicMaintenance ? 'MAINTENANCE' : values.serviceType,
      periodicMaintenance,
      serviceDate: values.serviceDate,
      mileage: Number(values.mileage),
      replacedParts: values.replacedParts.trim(),
      description: values.description.trim(),
      cost: values.cost.trim().replace(',', '.'),
    };
    const result = record ? await updateServiceRecord(record.id, body) : await createServiceRecord(body, isStaff);
    const message = record ? 'Servis kaydı güncellendi.' : appointment
      ? 'Servis kaydı oluşturuldu ve randevu tamamlandı.' : 'Servis kaydı oluşturuldu.';
    onSaved(message, '/service-records/' + result.id);
  }

  function changeValues(values, changedField) {
    if (changedField === 'vehicleId') {
      return { ...values, appointmentId: '', performedById: '', mileage: String(getVehicle(values.vehicleId)?.currentMileage ?? '') };
    }
    if (changedField === 'appointmentId') return { ...values, performedById: '' };
    return values;
  }

  function fields(values) {
    const appointment = getAppointment(values.appointmentId);
    const available = appointments.filter((item) => String(item.vehicleId) === values.vehicleId);
    const performer = record ? record.performedByName || 'Belirtilmedi'
      : isStaff ? user.fullName : appointment?.assignedStaffName;
    return [
      record ? { name: 'vehicleId', label: 'Araç', readOnly: true, value: formatPlate(record.plate) }
        : { name: 'vehicleId', label: 'Araç', type: 'select', options: vehicles.map((item) => ({ value: item.id, label: `${formatPlate(item.plate)} · ${item.brand} ${item.model}` })) },
      record ? { name: 'appointmentId', readOnly: true, ...linkedAppointment }
        : { name: 'appointmentId', label: 'Bağlı randevu', type: 'select', optional: true, placeholder: 'Randevusuz işlem',
          options: available.map((item) => ({ value: item.id, label: formatDate(item.appointmentDateTime, true) + ' · ' + item.requestDescription })),
          hint: 'Bağlı randevu, servis kaydı kaydedilince tamamlanır.' },
      performer ? { name: 'performedById', label: 'İşlemi yapan personel', readOnly: true, value: performer }
        : { name: 'performedById', label: 'İşlemi yapan personel', type: 'select',
          options: staffOptions(data.staff) },
      { name: 'serviceType', label: 'İşlem türü', type: 'select', options: serviceTypes },
      { name: 'serviceDate', label: 'İşlem tarihi', type: 'date', min: earliestServiceDate(appointment), max: localDate() },
      { name: 'mileage', label: 'İşlem kilometresi', type: 'number', min: 0, max: 2147483647, step: 1 },
      { name: 'cost', label: 'Toplam işlem maliyeti (TL)', placeholder: 'Örn. 1500,00' },
      { name: 'description', label: 'Yapılan işlem', type: 'textarea', maxLength: 2000, wide: true },
      { name: 'replacedParts', label: 'Değişen parçalar', type: 'textarea', optional: true, maxLength: 2000, wide: true },
    ];
  }

  const preselected = getAppointment(query.get('appointmentId'));
  const vehicle = getVehicle(String(preselected?.vehicleId ?? query.get('vehicleId'))) || found;
  const initial = {
    vehicleId: String(record?.vehicleId ?? vehicle?.id ?? ''),
    appointmentId: String(record?.appointmentId ?? preselected?.id ?? ''),
    performedById: '',
    serviceType: record?.serviceType === 'MAINTENANCE' && record.periodicMaintenance !== false ? 'PERIODIC_MAINTENANCE' : record?.serviceType ?? '',
    serviceDate: record?.serviceDate ?? localDate(),
    mileage: String(record?.mileage ?? vehicle?.currentMileage ?? ''),
    cost: String(record?.cost ?? ''),
    replacedParts: record?.replacedParts ?? '',
    description: record?.description ?? '',
  };
  const staleAppointment = !recordId && query.has('appointmentId') && !preselected;

  return <section className="page-content form-page">
    <a className="back-link" href={'#' + backPath}><Icon name="back" size={17} />{recordId ? 'Kayıt detayına dön' : 'Servis kayıtlarına dön'}</a>
    <PageHeading title={recordId ? 'Servis kaydını düzenle' : 'Servis kaydı oluştur'} />
    {isStaff && !recordId && <VehicleLookup onFound={setFound} />}
    {loading || error ? <AsyncState loading={loading} error={error} retry={retry} /> : staleAppointment
      ? <div className="empty-state"><h2>Randevu servis kaydı için hazır değil</h2><p>Randevu onaylandığında, personel atandığında ve randevu günü geldiğinde servis kaydı açılabilir.</p></div>
      : record || vehicles.length
        ? <EntryForm key={record?.id ?? found?.id ?? 'new'} initialValues={initial} fields={fields} validate={validate} onSave={save}
          layout={{ left: 'Araç ve randevu', right: 'İşlem bilgileri',
            names: ['vehicleId', 'appointmentId', 'performedById'] }}
          cancelHref={'#' + backPath} onValuesChange={changeValues} submitLabel={recordId ? 'Değişiklikleri kaydet' : 'Servis kaydını oluştur'} />
        : <div className="empty-state"><h2>Kayıt için araç seçin</h2>
          <p>{isStaff ? 'Plakayla arayarak servis kaydı açabilirsiniz.' : 'Servise kayıtlı araç bulunmuyor.'}</p></div>}
  </section>;
}
