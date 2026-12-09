/* Aplica o tema do sistema antes da primeira pintura da página. */
(() => {
  try {
    const saved = window.sessionStorage.getItem('jogaquando_theme');
    const light = saved === 'light' || (saved !== 'dark' && window.matchMedia('(prefers-color-scheme: light)').matches);
    document.documentElement.classList.toggle('light', light);
    document.documentElement.style.colorScheme = light ? 'light' : 'dark';
  } catch (_) {
    const light = window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches;
    document.documentElement.classList.toggle('light', Boolean(light));
    document.documentElement.style.colorScheme = light ? 'light' : 'dark';
  }
})();
