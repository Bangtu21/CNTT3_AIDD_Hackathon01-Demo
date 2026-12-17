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

export function createRequestGate() {
  let latestToken = 0;
  return {
    issue() {
      latestToken += 1;
      return latestToken;
    },
    invalidate() {
      latestToken += 1;
    },
    isCurrent(token) {
      return token === latestToken;
    },
  };
}
