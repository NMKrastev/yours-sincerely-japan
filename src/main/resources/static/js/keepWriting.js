// Long writing. The server forgets a visit after 30 minutes without a request, and with it the security code in the
// page's forms, so a story edit or a comment written for longer used to be refused when sent ("This letter is private").
// While something is typed, this asks the server every 10 minutes, which keeps the visit going, and puts the code it
// answers with into every form. It asks again at once when the page comes back after a long break (a laptop that
// slept, a phone that locked), and when typing starts again after one.
(() => {
    const codes = () => document.querySelectorAll('form input[type="hidden"][name="_csrf"]');
    if (!codes().length) {
        return;
    }

    const MINUTE = 60 * 1000;
    const wasSignedIn = !!document.getElementById('logout');
    let lastAsked = Date.now();
    let warned = false;

    const typed = () => [...document.querySelectorAll('form textarea, form input[type="text"]')]
        .some(field => field.value !== field.defaultValue);

    const signedOutWarning = () => {
        if (warned) {
            return;
        }
        warned = true;
        const note = document.createElement('div');
        note.className = 'alert alert-danger text-center m-3';
        note.setAttribute('role', 'alert');
        note.textContent = 'You were signed out while this page was open. Copy what you wrote somewhere safe, '
            + 'then sign in again and paste it back.';
        (document.getElementById('main') || document.body).prepend(note);
    };

    const ask = async () => {
        lastAsked = Date.now();
        try {
            const answer = await fetch('/session/keep', {credentials: 'same-origin', cache: 'no-store'});
            if (!answer.ok) {
                return;
            }
            const {token, signedIn} = await answer.json();
            codes().forEach(code => code.value = token);
            if (wasSignedIn && !signedIn && typed()) {
                signedOutWarning();
            }
        } catch (e) {
            // No connection just now: the next try will do it.
        }
    };

    setInterval(() => typed() && ask(), 10 * MINUTE);
    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible' && Date.now() - lastAsked > 20 * MINUTE) {
            ask();
        }
    });
    document.addEventListener('input', () => {
        if (Date.now() - lastAsked > 20 * MINUTE) {
            ask();
        }
    });
})();
