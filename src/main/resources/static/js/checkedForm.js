// reCAPTCHA's check starts with a press of the button. It turns the button off while it checks, calls
// sendCheckedForm, and only then turns the button on again. One such button on a page; sign-up has its own way.
(() => {
    const button = document.querySelector('button.g-recaptcha');
    const form = button?.form;
    if (!form) {
        return;
    }
    let noAnswer;

    window.sendCheckedForm = () => {
        clearTimeout(noAnswer);
        // After reCAPTCHA has turned the button on again, it is off only while the form is on its way (sendOnce.js).
        setTimeout(() => {
            if (!button.disabled) {
                form.requestSubmit();
            }
        });
    };

    // No answer, for example when the connection broke: the form goes without one, and the site's reply says what to do.
    // For v3 keys only: with v2 keys a puzzle can take longer.
    form.addEventListener('click', event => {
        if (event.target !== button) {
            return;
        }
        clearTimeout(noAnswer);
        noAnswer = setTimeout(() => {
            button.disabled = false;
            form.requestSubmit();
        }, 15_000);
    }, true);
    form.addEventListener('submit', () => clearTimeout(noAnswer));
})();
