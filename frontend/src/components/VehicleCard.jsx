import { formatNumber } from '../utils/vehicle';

export default function VehicleCard({ vehicle, basePath = '/vehicles' }) {
  const detail = `#${basePath}/${vehicle.id}`;

  return (
    <>
      <a className="plate-text grouped-plate" href={detail}>{vehicle.plate}</a>
      <div className="grouped-primary">
        <strong>{vehicle.brand} {vehicle.model}</strong>
        <small>{vehicle.engineInfo || 'Motor bilgisi belirtilmedi'}</small>
      </div>
      <span className="grouped-year"><span className="sr-only">Model yılı </span>{vehicle.modelYear ?? '—'}</span>
      <span className="grouped-mileage">{formatNumber(vehicle.currentMileage)} km</span>
      <div className="grouped-actions">
        <a className="grouped-link" href={detail} aria-label={`${vehicle.plate} detaylarını gör`}>Detay</a>
        <a className="grouped-link" href={detail + '/edit'} aria-label={`${vehicle.plate} aracını düzenle`}>Düzenle</a>
      </div>
    </>
  );
}
