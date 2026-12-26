// Google's reCAPTCHA is larger than the rest of the page, and it tells Google about the visit. So it is fetched only when
// somebody starts to use a form that needs it, not for everyone who opens the page to read.
(() => {
    const buttons = document.querySelectorAll('button.g-recaptcha');
    let asked = false;
    let ready = false;
    let pressed;

    // Google calls this once its check sits on the buttons.
    window.recaptchaIsReady = () => {
        ready = true;
        const button = pressed;
        pressed = undefined;
        // Not if the form was closed or already sent meanwhile (checkedForm.js).
        if (button && !button.disabled && button.offsetParent) {
            button.click();
        }
    };

    const fetchOnce = () => {
        if (asked) {
            return;
        }
        asked = true;
        const script = document.createElement('script');
        script.src = 'https://www.google.com/recaptcha/api.js?onload=recaptchaIsReady';
        // The connection broke: the next touch of the form tries again.
        script.onerror = () => {
            asked = false;
            script.remove();
        };
        document.body.append(script);
    };

    buttons.forEach(button => {
        const form = button.form;
        form.addEventListener('focusin', fetchOnce);
        form.addEventListener('pointerdown', fetchOnce);
        if (form.contains(document.activeElement)) {
            fetchOnce();
        }
        // Pressed before the check is there: press again when it is. If it never comes, checkedForm.js sends the form.
        button.addEventListener('click', event => {
            if (!ready) {
                event.preventDefault();
                event.stopImmediatePropagation();
                pressed = button;
                fetchOnce();
            }
        });
        form.addEventListener('submit', () => pressed = undefined);
    });
})();
