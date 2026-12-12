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

    photo.addEventListener('change', async () => {
        error.textContent = '';
        if (!photo.files.length) {
            return;
        }
        send.disabled = true;
        try {
            const files = new DataTransfer();
            files.items.add(await smallerPhoto(photo.files[0]));
            photo.files = files.files;
        } catch (e) {
            photo.value = '';
            error.textContent = "We can't read this photo. Please use a JPEG, PNG or WebP photo.";
        }
        send.disabled = false;
    });

    form.addEventListener('submit', () => send.disabled = true);
    // Back from the next page: the browser may show this one as it was left.
    window.addEventListener('pageshow', () => send.disabled = false);
})();
