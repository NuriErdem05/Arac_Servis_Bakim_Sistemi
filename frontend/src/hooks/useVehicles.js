import { useCallback } from 'react';
import { getVehicle, getVehicles } from '../services/vehicleService';
import { useResource } from './useResource';

export function useVehicles(id) {
  const load = useCallback(
    (signal) => id === undefined ? getVehicles(signal) : getVehicle(id, signal),
    [id],
  );
  return useResource(load);
}
