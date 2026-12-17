export function onReportError(message) {
  return {
    reportError: message,
    banner: { type: "err", text: message },
  };
}

export function onReportSuccess(prevBanner, clearBannerOnRecovery) {
  const nextBanner =
    clearBannerOnRecovery && prevBanner?.type === "err" ? null : prevBanner;
  return {
    reportError: null,
    banner: nextBanner,
  };
}
