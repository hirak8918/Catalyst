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
  for (const link of document.querySelectorAll('.preview')) {
    link.addEventListener('click', event => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      const image = link.querySelector('img');
      const preview = dialog.querySelector('img');
      preview.src = image.src;
      preview.alt = image.alt;
      dialog.showModal();
    });
  }
  dialog.addEventListener('click', event => {
    if (event.target === dialog || event.target.closest('button')) dialog.close();
  });
}
