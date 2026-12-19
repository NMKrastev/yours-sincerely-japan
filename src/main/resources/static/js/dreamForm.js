// The form for a new dream: counts the characters, makes a big photo smaller, and sends only once.
(() => {
    const form = document.getElementById('dream-form');
    const words = document.getElementById('words');
    const photo = document.getElementById('photo');
    const error = document.getElementById('photo-error');
    const send = form.querySelector('button[type="submit"]');

    const count = document.getElementById('words-count');
    const showCount = () => count.textContent = `${words.value.length} / ${words.maxLength}`;
    words.addEventListener('input', showCount);
    showCount();

    shrinkChosenPhoto(photo, error, send);

    form.addEventListener('submit', () => send.disabled = true);
    // Back from the next page: the browser may show this one as it was left.
    window.addEventListener('pageshow', () => send.disabled = false);
})();
