// "Save" and "I want to go": sends the form in the background and swaps in the new buttons, so the page stays where it is.
// Without this script the forms still work: the story page opens again at the buttons.
document.addEventListener('submit', (event) => {

    const form = event.target;
    const keep = form.closest('#keep');

    if (!keep) {
        return;
    }

    event.preventDefault();

    // A second click while the first is on its way.
    if (keep.dataset.busy) {
        return;
    }
    keep.dataset.busy = 'true';

    const number = [...keep.querySelectorAll('form')].indexOf(form);

    fetch(form.action, {method: 'POST', body: new FormData(form)})
        .then(response => response.text().then(html => {
            const updated = new DOMParser().parseFromString(html, 'text/html').getElementById('keep');
            const button = updated && updated.querySelectorAll('form button')[number];
            if (!response.ok || !button) {
                // Signed out in the meantime, or the story is gone: let the browser show that page.
                throw new Error('Keeping the story answered ' + response.status);
            }
            keep.replaceWith(updated);
            // Screen readers read the button's new words.
            button.focus({preventScroll: true});
        }))
        .catch(() => form.submit());
});
