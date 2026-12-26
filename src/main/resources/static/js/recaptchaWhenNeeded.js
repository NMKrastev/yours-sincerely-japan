// Google's reCAPTCHA is larger than the rest of the page. A form on the page itself gets it once the page has loaded, so
// the page doesn't wait for it. A form in a window of the page (Bootstrap's modal) gets it when somebody opens that
// window: most people who open their account settings change nothing. A form sent before it is there goes without an
// answer, and the site's reply says to try once more.
(() => {
    let asked = false;
    const fetchOnce = () => {
        if (asked) {
            return;
        }
        asked = true;
        const script = document.createElement('script');
        script.src = 'https://www.google.com/recaptcha/api.js';
        // The connection broke: opening the window again tries again.
        script.onerror = () => {
            asked = false;
            script.remove();
        };
        document.body.append(script);
    };

    document.querySelectorAll('button.g-recaptcha').forEach(button => {
        const modal = button.closest('.modal');
        if (modal) {
            modal.addEventListener('show.bs.modal', fetchOnce);
        } else if (document.readyState === 'complete') {
            fetchOnce();
        } else {
            window.addEventListener('load', fetchOnce);
        }
    });
})();
