/*
 * Light or dark: follows the visitor's device until they use the switch in the menu, then
 * remembers their choice in this browser. Runs in the page's head, before anything is drawn,
 * so a dark page never flashes white first.
 */
(() => {
    const KEY = 'theme';
    const root = document.documentElement;
    const deviceIsDark = window.matchMedia('(prefers-color-scheme: dark)');

    // Storage can be switched off in the browser: then the device's setting is all there is.
    const read = () => {
        try {
            const saved = localStorage.getItem(KEY);
            return saved === 'light' || saved === 'dark' ? saved : null;
        } catch (e) {
            return null;
        }
    };
    const deviceTheme = () => deviceIsDark.matches ? 'dark' : 'light';
    const apply = () => root.setAttribute('data-bs-theme', read() || deviceTheme());

    apply();
    deviceIsDark.addEventListener('change', apply);
    window.addEventListener('storage', apply); // switched in another tab

    document.addEventListener('click', (event) => {
        if (!(event.target instanceof Element) || !event.target.closest('.theme-switch')) {
            return;
        }
        const next = root.getAttribute('data-bs-theme') === 'dark' ? 'light' : 'dark';
        root.setAttribute('data-bs-theme', next);
        try {
            // Back to what the device uses: forget the choice, and follow the device again.
            if (next === deviceTheme()) {
                localStorage.removeItem(KEY);
            } else {
                localStorage.setItem(KEY, next);
            }
        } catch (e) {
            // Not remembered, but this page still changes.
        }
    });
})();
