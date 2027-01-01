// Runs before the first paint, so a stored theme never flashes. External because of the CSP.
try {
  var theme = localStorage.getItem('pulsenet.theme');
  if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme;
} catch (e) {
  // Storage can be unavailable; the system theme applies.
}
