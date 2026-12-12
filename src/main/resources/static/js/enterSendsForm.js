// Enter presses the form's button, from any of its fields and also when nothing is selected, as when Chrome
// has filled in a saved email and password. Browsers normally do this for a selected field by themselves, but
// an extension or an input method can get in the way, so the page doesn't count on it.
(() => {
    const form = document.querySelector('form[data-enter-sends]');
    const button = form.querySelector('button:not([type="button"])');

    window.addEventListener('keydown', event => {
        // While composing (Japanese, for example), Enter accepts the word.
        if (event.key !== 'Enter' || event.repeat || event.isComposing) {
            return;
        }
        const field = event.target.closest?.('input:not([type="file"])');
        const elsewhere = event.target.closest?.('input, textarea, select, button, a, summary, [contenteditable]');
        if (field ? field.form !== form : elsewhere) {
            return;
        }
        event.preventDefault();
        // Chrome lets the page read a saved password only after a key or click, so wait until this one is done.
        setTimeout(() => button.click());
    }, true);
})();
