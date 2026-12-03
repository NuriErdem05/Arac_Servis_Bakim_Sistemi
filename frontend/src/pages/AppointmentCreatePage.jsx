import Icon from '../components/Icon';
import { useResource } from '../hooks/useResource';
import { getServiceVehicles, getVehicles } from '../services/vehicleService';
import { createAppointment } from '../services/appointmentService';
import { getAvailableSlots, timeRange } from '../services/calendarService';
import { formatDate, positiveId } from '../utils/appointment';
import PageHeading from '../components/PageHeading';
import AsyncState from '../components/AsyncState';
import EntryForm from '../components/EntryForm';

const slotDay = (slot) => slot.start.slice(0, 10);

export default function AppointmentCreatePage({ query, onSaved, user }) {
  const isAdmin = user.role === 'ADMIN';
  const { data: vehicles, loading, error, retry } = useResource(isAdmin ? getServiceVehicles : getVehicles);
  const availability = useResource(getAvailableSlots);
  const slots = availability.data ?? [];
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
      });
      onSaved('Randevu oluşturuldu. Durumu: Onay bekliyor.', '/appointments/' + result.id);
    } catch (failure) {
      if (failure.status === 409) availability.retry();
      throw failure;
    }
  }

  function fields(values) {
    const times = slots.filter((slot) => slotDay(slot) === values.day);
    return [
      { name: 'vehicleId', label: 'Araç', type: 'select', options: options(vehicles, (item) => `${item.plate} · ${item.brand} ${item.model}`) },
      { name: 'day', label: 'Tarih', type: 'select', placeholder: 'Tarih seçin', options: days.map((day) => ({ value: day, label: formatDate(day) })) },
      {
        name: 'appointmentDateTime', label: 'Saat', type: 'select', wide: true,
        placeholder: values.day ? 'Saat seçin' : 'Önce tarih seçin',
        value: times.some((slot) => slot.start === values.appointmentDateTime) ? values.appointmentDateTime : '',
        options: times.map((slot) => ({ value: slot.start, label: timeRange(slot) })),
      },
      { name: 'requestDescription', label: 'Talep açıklaması', type: 'textarea', maxLength: 1000, wide: true },
    ];
  }

  return (
    <section className="page-content form-page">
      <a className="back-link" href="#/appointments"><Icon name="back" size={17} />Randevulara dön</a>
      <PageHeading title="Randevu oluştur" description="Aracı ve servisin açtığı boş randevu saatlerinden birini seçin." />
      {loading || error ? <AsyncState loading={loading} error={error} retry={retry} />
        : !vehicles.length ? (
          <div className="empty-state">
            <h2>Kayıtlı araç bulunmuyor</h2>
            <p>Randevu oluşturmak için kayıtlı bir araç gerekiyor.</p>
            <a className="button button-primary" href={isAdmin ? '#/service/vehicles/new' : '#/vehicles/new'}>Araç ekle</a>
          </div>
        ) : availability.error || (availability.loading && !availability.data) ? (
          <AsyncState loading={availability.loading} error={availability.error} retry={availability.retry} />
        ) : !slots.length ? (
          <div className="empty-state">
            <h2>Boş randevu saati bulunmuyor</h2>
            {isAdmin
              ? <a className="button button-primary" href="#/appointments/calendar">Randevu takvimini aç</a>
              : <button type="button" className="button button-secondary" onClick={availability.retry}>Tekrar kontrol et</button>}
          </div>
        ) : (
          <EntryForm
            initialValues={{ vehicleId: query.get('vehicleId') || '', day: '', appointmentDateTime: '', requestDescription: '' }}
            fields={fields}
            validate={validate}
            onSave={save}
            onValuesChange={(next, name) => name === 'day' ? { ...next, appointmentDateTime: '' } : next}
            cancelHref="#/appointments"
            submitLabel="Randevuyu oluştur"
          >
            <h2>Randevu bilgileri</h2>
            <p>Atanan personeli randevu onaylandığında görebilirsiniz.</p>
          </EntryForm>
        )}
    </section>
  );
}
