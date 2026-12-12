// Buttons like "Save", "I want to go" and "Me too": sends the form in the background and swaps in the new version of the
// part around it (data-in-place, with an id), so the page stays where it is. Without this script the forms still work.
document.addEventListener('submit', (event) => {

    const form = event.target;
    const part = form.closest('[data-in-place]');

    if (!part) {
        return;
    }

    event.preventDefault();

    // A second click while the first is on its way.
    if (part.dataset.busy) {
        return;
    }
    part.dataset.busy = 'true';

    const number = [...part.querySelectorAll('form')].indexOf(form);

    fetch(form.action, {method: 'POST', body: new FormData(form)})
        .then(response => response.text().then(html => {
            const updated = new DOMParser().parseFromString(html, 'text/html').getElementById(part.id);
            const button = updated && updated.querySelectorAll('form button')[number];
            if (!response.ok || !button) {
                // Signed out in the meantime, or it is gone: let the browser show that page.
                throw new Error('The form answered ' + response.status);
            }
            part.replaceWith(updated);
            // Screen readers read the button's new words.
            button.focus({preventScroll: true});
        }))
        .catch(() => form.submit());
});
