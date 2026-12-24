import { useState } from 'react';
import ActionButton from '../components/ActionButton';
import VehicleLookup from '../components/VehicleLookup';
import Icon from '../components/Icon';
import { useResource } from '../hooks/useResource';
import { getVehicles } from '../services/vehicleService';
import { createAppointment } from '../services/appointmentService';
import { getAvailableSlots } from '../services/calendarService';
import { formatPlate } from '../utils/vehicle';
import { positiveId } from '../utils/appointment';
import PageHeading from '../components/PageHeading';
import AsyncState from '../components/AsyncState';
import EntryForm from '../components/EntryForm';

const slotDay = (slot) => slot.start.slice(0, 10);

export default function AppointmentCreatePage({ query, onSaved, user }) {
  const isStaff = user.role === 'STAFF';
  const canManage = user.role !== 'USER';
  const [found, setFound] = useState(null);
  const { data, loading, error, retry } = useResource(getVehicles);
  const eligible = (data || []).filter((item) => item.canCreateAppointment !== false);
  const vehicles = found ? [found, ...eligible.filter((item) => item.id !== found.id)] : eligible;
  const mayConfirm = (vehicle) => Boolean(vehicle) && canManage && (!isStaff || vehicle.ownerId !== user.id);
  const availability = useResource(getAvailableSlots);
  const slots = [...(availability.data ?? [])].sort((a, b) => a.start.localeCompare(b.start));
  const days = [...new Set(slots.map(slotDay))];
  const options = (items, label) => items.map((item) => ({ value: String(item.id), label: label(item) }));

  function validate(values) {
    const errors = {};
    if (!vehicles.some((item) => String(item.id) === values.vehicleId)) errors.vehicleId = 'Kayıtlı bir araç seçin.';
    if (!days.includes(values.day)) errors.day = 'Randevu gününü seçin.';
    if (!slots.some((slot) => slot.start === values.appointmentDateTime && slotDay(slot) === values.day)) {
      errors.appointmentDateTime = 'Boş bir randevu saati seçin.';
    }
    if (!values.requestDescription.trim()) errors.requestDescription = 'Talebinizi açıklayın.';
    else if (values.requestDescription.trim().length > 1000) errors.requestDescription = 'Açıklama en fazla 1000 karakter olabilir.';
    return errors;
  }

  async function save(values) {
    const vehicle = vehicles.find((item) => String(item.id) === values.vehicleId);
    if (!positiveId(vehicle?.ownerId)) throw new Error('Aracın sahip bilgisi alınamadı. Araç kaydını kontrol edin.');
    try {
      const result = await createAppointment({
        vehicleId: vehicle.id,
        ownerId: vehicle.ownerId,
        appointmentDateTime: values.appointmentDateTime,
        requestDescription: values.requestDescription.trim(),
        confirmed: mayConfirm(vehicle) && values.confirmed === 'yes',
      });
      onSaved(result.status === 'CONFIRMED' ? 'Randevu onaylı olarak oluşturuldu.' : 'Randevu talebi gönderildi.', '/appointments/' + result.id);
    } catch (failure) {
      if (failure.status === 409) availability.retry();
      throw failure;
    }
  }

  function fields(values) {
    const vehicle = vehicles.find((item) => String(item.id) === values.vehicleId);
    const times = slots.filter((slot) => slotDay(slot) === values.day);
    return [
      { name: 'vehicleId', label: 'Araç', type: 'select', options: options(vehicles, (item) => `${formatPlate(item.plate)} · ${item.brand} ${item.model}${item.owner?.fullName ? ' · ' + item.owner.fullName : ''}`) },
      { name: 'day', label: values.day ? 'Tarih · ' + values.day.slice(0, 4) : 'Tarih', type: 'choices', wide: true, options: days.map((day) => ({
        value: day, label: new Date(day + 'T12:00:00').toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' }),
      })) },
      {
        name: 'appointmentDateTime', label: 'Servise geliş saati', type: 'choices', wide: true,
        placeholder: values.day ? 'Saat seçin' : 'Önce tarih seçin',
        value: times.some((slot) => slot.start === values.appointmentDateTime) ? values.appointmentDateTime : '',
        options: times.map((slot) => ({ value: slot.start, label: slot.start.slice(11, 16) })),
      },
      { name: 'requestDescription', label: 'Talep açıklaması', type: 'textarea', maxLength: 1000, wide: true },
      ...(mayConfirm(vehicle) ? [{ name: 'confirmed', label: 'Talep durumu', type: 'select', options: [
        { value: 'no', label: 'Onay bekliyor' }, { value: 'yes', label: 'Müşteri ile teyit edildi' },
      ] }] : []),

    ];
  }

  return (
    <section className="page-content form-page">
      <a className="back-link" href="#/appointments"><Icon name="back" size={17} />Randevulara dön</a>
      <PageHeading title="Randevu oluştur" />
      {isStaff && <VehicleLookup forAppointment onFound={setFound} />}
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} />
        : !vehicles.length ? (
          <div className="empty-state">
            <h2>Randevu için araç gerekli</h2>
            <p>{isStaff ? 'Kayıtlı bir aracı plakayla arayın veya Araçlar menüsünden yeni araç ekleyin.'
              : 'Randevu oluşturmadan önce araç listenize bir araç ekleyin.'}</p>
          </div>
        ) : availability.error || (availability.loading && !availability.data) ? (
          <AsyncState loading={availability.loading} error={availability.error} retry={availability.retry} />
        ) : !slots.length ? (
          <div className="empty-state">
            <h2>Boş randevu saati bulunmuyor</h2>
            {canManage && <p>Geliş saatlerini Randevu takvimi menüsünden açabilirsiniz.</p>}
            <ActionButton icon="refresh" onClick={availability.retry}>Saatleri tekrar kontrol et</ActionButton>
          </div>
        ) : (
          <EntryForm key={found?.id || 'new'}
            layout={{ left: 'Araç ve talep', right: 'Gün ve saat', names: ['vehicleId', 'requestDescription', 'confirmed'] }}
            initialValues={{ vehicleId: String(found?.id ?? query.get('vehicleId') ?? ''), day: days[0], appointmentDateTime: '', requestDescription: '', confirmed: 'no' }}
            fields={fields}
            validate={validate}
            onSave={save}
            onValuesChange={(next, name) => name === 'day' ? { ...next, appointmentDateTime: '' } : name === 'vehicleId' ? { ...next, confirmed: 'no' } : next}
            submitLabel={canManage ? 'Randevuyu oluştur' : 'Talebi gönder'}
          />
        )}
    </section>
  );
}
