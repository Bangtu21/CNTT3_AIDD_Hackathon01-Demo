export function acquireLock(inFlightSet, key) {
  if (inFlightSet.has(key)) {
    return false;
  }
  inFlightSet.add(key);
  return true;
}

export function releaseLock(inFlightSet, key) {
  inFlightSet.delete(key);
}
