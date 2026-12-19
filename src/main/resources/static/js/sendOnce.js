// Forms marked with data-send-once: a second press of the button while the first is still on its way does nothing.
(() => {
    const buttons = form => form.querySelectorAll('button[type="submit"]');

    // Runs after the page's own checks, so a form they stopped can be sent again.
    document.addEventListener('submit', event => {
        if (!event.defaultPrevented && event.target.matches('[data-send-once]')) {
            buttons(event.target).forEach(button => button.disabled = true);
        }
    });
    // Back from the next page: the browser may show this one as it was left.
    window.addEventListener('pageshow', () => document.querySelectorAll('[data-send-once]')
        .forEach(form => buttons(form).forEach(button => button.disabled = false)));
})();
