const tour = document.querySelector('#tour');
const shots = [...tour.querySelectorAll('.shot')];
const dialog = document.querySelector('dialog');
const preview = dialog.querySelector('img');
const qr = document.querySelector('.code img');
let current = 0;

function select(index) {
  const count = shots.length;
  current = (index + count) % count;
  const half = Math.floor(count / 2);
  shots.forEach((shot, i) => {
    const slot = (i - current + count + half) % count - half;
    shot.dataset.slot = slot;
    shot.tabIndex = slot === 0 ? 0 : -1;
  });
  const selected = shots[current];
  document.querySelectorAll('.caption').forEach(caption => {
    const number = document.createElement('b');
    number.textContent = String(current + 1).padStart(2, '0') + ' / ' + String(count).padStart(2, '0');
    caption.replaceChildren(number, selected.dataset.name);
  });
  preview.src = selected.href;
  preview.alt = selected.querySelector('img').alt;
  if (!dialog.open && shots.includes(document.activeElement)) {
    selected.focus({ preventScroll: true });
  }
}

select(0);
tour.querySelector('.paging').hidden = false;
for (const container of [tour, dialog]) {
  container.querySelector('.prev').onclick = () => select(current - 1);
  container.querySelector('.next').onclick = () => select(current + 1);
  container.addEventListener('keydown', event => {
    if (dialog.classList.contains('qr') && dialog.open) return;
    if (event.key === 'ArrowLeft') select(current - 1);
    if (event.key === 'ArrowRight') select(current + 1);
  });

  let start;
  container.addEventListener('touchstart', event => {
    start = event.touches.length === 1 ? event.touches[0] : null;
  }, { passive: true });
  container.addEventListener('touchend', event => {
    if (!start || (dialog.open && dialog.classList.contains('qr'))) return;
    const end = event.changedTouches[0];
    const dx = end.clientX - start.clientX;
    const dy = end.clientY - start.clientY;
    if (Math.abs(dx) > Math.max(42, Math.abs(dy))) {
      if (event.cancelable) event.preventDefault();
      select(current + (dx < 0 ? 1 : -1));
    }
  });
}

if (typeof dialog.showModal === 'function') {
  for (const link of document.querySelectorAll('.shot, .scan, .code')) {
    link.addEventListener('click', event => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      const index = shots.indexOf(link);
      dialog.classList.toggle('qr', index === -1);
      dialog.setAttribute('aria-label', index === -1 ? 'Download QR code' : 'Screenshot preview');
      if (index === -1) {
        preview.src = qr.src;
        preview.alt = qr.alt;
      } else {
        select(index);
      }
      dialog.showModal();
    });
  }
  dialog.querySelector('.close').onclick = () => dialog.close();
  dialog.onclick = event => {
    if (event.target === dialog) dialog.close();
  };
  dialog.onclose = () => {
    if (!dialog.classList.contains('qr')) shots[current].focus({ preventScroll: true });
  };
}
