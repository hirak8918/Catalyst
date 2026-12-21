const menu = document.querySelector('.menu');
const nav = document.querySelector('#links');
const mobile = matchMedia('(max-width: 720px)');

function setMenu(open) {
  menu.hidden = !mobile.matches;
  menu.setAttribute('aria-expanded', String(open));
  nav.classList.toggle('collapsed', !open);
}

setMenu(false);
mobile.addEventListener('change', () => setMenu(false));
menu.addEventListener('click', event => {
  setMenu(nav.classList.contains('collapsed'));
  if (event.detail === 0 && !nav.classList.contains('collapsed')) nav.querySelector('a').focus();
});
nav.addEventListener('click', () => setMenu(false));
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && menu.getAttribute('aria-expanded') === 'true') {
    setMenu(false);
    menu.focus();
  }
});

// The pins and the thread endpoints share the board's 600 × 560 coordinate space.
const board = document.querySelector('.board');
const notes = [...board.querySelectorAll('.paper')];
const threads = [...board.querySelectorAll('[data-link]')];
const reset = board.querySelector('.reset');
const hint = board.querySelector('.hint');
const start = notes.map(note => ({
  x: Number(note.style.getPropertyValue('--x')),
  y: Number(note.style.getPropertyValue('--y'))
}));
const pins = start.slice();
const directions = {ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1]};
let drag = null;
hint.hidden = false;

function place(index, point) {
  pins[index] = point;
  const note = notes[index];
  note.style.setProperty('--x', point.x);
  note.style.setProperty('--y', point.y);
  for (const thread of threads) {
    const [a, b] = [...thread.dataset.link].map(i => pins[i]);
    // Keep each strand's original curvature as the pins move apart.
    const [dx, dy] = thread.dataset.bend.split(' ').map(Number);
    const control = [(a.x + b.x) / 2 + dx, (a.y + b.y) / 2 + dy];
    thread.setAttribute('d', 'M' + a.x + ' ' + a.y + 'Q' + control.join(' ') + ' ' + b.x + ' ' + b.y);
  }
  hint.hidden = pins.some((pin, i) => pin !== start[i]);
  reset.hidden = !hint.hidden;
}

function move(index, x, y) {
  const note = notes[index];
  const scale = 600 / board.clientWidth;
  const margin = note.offsetWidth * scale / 2 + 16;
  place(index, {
    x: Math.min(600 - margin, Math.max(margin, x)),
    y: Math.min(558 - note.offsetHeight * scale, Math.max(40, y))
  });
}

notes.forEach((note, index) => {
  note.tabIndex = 0;
  note.setAttribute('aria-describedby', 'instructions');
  function lift() {
    notes.forEach(other => other.style.zIndex = other === note ? '1' : '');
  }
  note.addEventListener('pointerdown', event => {
    if (drag || event.button !== 0 || !event.isPrimary) return;
    note.setPointerCapture(event.pointerId);
    lift();
    note.classList.add('moving');
    drag = {id: event.pointerId, x: event.clientX, y: event.clientY, origin: pins[index]};
  });
  note.addEventListener('pointermove', event => {
    if (drag?.id !== event.pointerId) return;
    const scale = 600 / board.clientWidth;
    move(index, drag.origin.x + (event.clientX - drag.x) * scale,
                drag.origin.y + (event.clientY - drag.y) * scale);
  });
  note.addEventListener('lostpointercapture', () => {
    note.classList.remove('moving');
    drag = null;
  });
  note.addEventListener('keydown', event => {
    if (event.key === 'Escape') place(index, start[index]);
    const direction = directions[event.key];
    if (!direction) return;
    event.preventDefault();
    lift();
    const step = event.shiftKey ? 30 : 10;
    move(index, pins[index].x + direction[0] * step, pins[index].y + direction[1] * step);
  });
});

reset.addEventListener('click', () => {
  notes.forEach((note, i) => {
    note.style.zIndex = '';
    place(i, start[i]);
  });
  notes[0].focus({preventScroll: true});
});

const slides = [...document.querySelectorAll('.steps details')];
const screenshot = document.querySelector('#screen');
const full = document.querySelector('#full');
const dialog = document.querySelector('dialog');
let current = 0;

function selectSlide(index) {
  current = (index + slides.length) % slides.length;
  slides.forEach((step, i) => step.open = i === current);
  const {image, alt} = slides[current].dataset;
  screenshot.alt = alt;
  full.href = screenshot.src = 'assets/' + image + '.webp';
  document.querySelector('#count').textContent = (current + 1) + ' / ' + slides.length;
}

slides.forEach((slide, i) => {
  slide.querySelector('summary').addEventListener('click', event => {
    if (slide.open) return;
    event.preventDefault();
    selectSlide(i);
  });
});
document.querySelector('#previous').addEventListener('click', () => selectSlide(current - 1));
document.querySelector('#next').addEventListener('click', () => selectSlide(current + 1));
document.querySelector('.paging').hidden = false;
selectSlide(0);

if (dialog.showModal) {
  full.addEventListener('click', event => {
    event.preventDefault();
    const preview = dialog.querySelector('img');
    preview.src = screenshot.src;
    preview.alt = screenshot.alt;
    dialog.showModal();
  });
  dialog.addEventListener('click', event => {
    if (event.target === dialog || event.target.closest('button')) dialog.close();
  });
}
