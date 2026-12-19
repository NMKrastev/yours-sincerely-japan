// Forms marked with data-send-once: a second press of the button while the first is still on its way does nothing.
(() => {
    const setDisabled = (form, disabled) =>
        form.querySelectorAll('button[type="submit"]').forEach(button => button.disabled = disabled);

    // Runs after the page's own checks, so a form they stopped can be sent again.
    document.addEventListener('submit', event => {
        const form = event.target;
        if (event.defaultPrevented || !form.matches('[data-send-once]')) {
            return;
        }
        setDisabled(form, true);
        // Still here? Then the sending was stopped. While the site restarts, an answer can take 30 seconds.
        setTimeout(() => setDisabled(form, false), 35_000);
    });
    // Back from the next page: the browser may show this one as it was left.
    window.addEventListener('pageshow', () => document.querySelectorAll('[data-send-once]')
        .forEach(form => setDisabled(form, false)));
})();
