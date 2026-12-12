// The browser sends a form on Enter only while one of its fields is selected. When it has filled in a saved
// email and password by itself, nothing is selected and Enter does nothing, so press the button here.
(() => {
    const button = document.querySelector('form[data-enter-sends] button:not([type="button"])');

    document.addEventListener('keydown', event => {
        if (event.key !== 'Enter' || event.repeat || event.isComposing || document.activeElement !== document.body) {
            return;
        }
        event.preventDefault();
        // Chrome lets the page read a saved password only after a key or click, so wait until this one is done.
        setTimeout(() => button.click());
    });
})();
