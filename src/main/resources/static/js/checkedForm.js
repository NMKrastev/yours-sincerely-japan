// reCAPTCHA's check starts with a press of the button. It turns the button off while it checks, calls the function in
// data-callback, and only then turns the button on again. That function isn't told which button it was, so each button
// gets its own here, before Google's script looks for it. Sign-up has its own way.
document.querySelectorAll('button.g-recaptcha').forEach((button, number) => {
    const form = button.form;
    const callback = `sendCheckedForm${number}`;
    button.dataset.callback = callback;
    let noAnswer;
    let closed = false;

    const stopWaiting = () => {
        clearTimeout(noAnswer);
        noAnswer = undefined;
    };

    window[callback] = () => {
        stopWaiting();
        if (closed) {
            return;
        }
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
        stopWaiting();
        closed = false;
        noAnswer = setTimeout(() => {
            noAnswer = undefined;
            button.disabled = false;
            form.requestSubmit();
        }, 15_000);
    }, true);
    form.addEventListener('submit', stopWaiting);
    // The browser stopped it, for example at an empty field: the form must not go by itself while they type.
    form.addEventListener('invalid', stopWaiting, true);

    // A form in a window of the page (Bootstrap's modal) that was closed during the check isn't sent.
    document.addEventListener('hide.bs.modal', event => {
        if (noAnswer !== undefined && event.target.contains(form)) {
            stopWaiting();
            closed = true;
            button.disabled = false;
        }
    });
});
