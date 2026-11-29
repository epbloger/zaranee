(() => {
  const tasks = [...document.querySelectorAll('.demo-task')];
  const count = document.getElementById('demo-count');
  const progress = document.getElementById('demo-progress');
  const refresh = () => {
    const done = tasks.filter(t => t.getAttribute('aria-pressed') === 'true').length;
    if (count) count.textContent = 'Выполнено ' + done + ' из ' + tasks.length;
    if (progress && tasks.length) progress.style.width = (100 * done / tasks.length) + '%';
  };
  tasks.forEach(task => task.addEventListener('click', () => {
    const done = task.getAttribute('aria-pressed') !== 'true';
    task.setAttribute('aria-pressed', String(done));
    task.querySelector('.tick').textContent = done ? '✓' : '';
    refresh();
  }));
  if ('IntersectionObserver' in window && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    const observer = new IntersectionObserver(entries => entries.forEach(entry => {
      if (entry.isIntersecting) { entry.target.classList.add('visible'); observer.unobserve(entry.target); }
    }), { threshold: 0.05 });
    document.querySelectorAll('.feature, .promo-grid figure, .steps article').forEach(el => {
      el.classList.add('js-reveal'); observer.observe(el);
    });
  }
})();
