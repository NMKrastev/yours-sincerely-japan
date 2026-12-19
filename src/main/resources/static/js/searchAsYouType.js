// The search page: shows the stories while the reader is typing. Without this script the Search button does the same.
{
    const PAUSE = 300;
    const JAPANESE = /[\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}]/u;

    const box = document.getElementById('search-text');
    const status = document.getElementById('search-status');
    let shown = box.value.trim();
    let timer;
    let request;

    // One letter is too little to look for.
    const searchable = text => text.length > 1 || JAPANESE.test(text) ? text : '';

    const search = async () => {
        const text = searchable(box.value.trim());
        if (text === shown) {
            return;
        }
        shown = text;

        // An older answer must not replace a newer one.
        request?.abort();
        request = new AbortController();

        const address = text ? `${box.form.action}?q=${encodeURIComponent(text)}` : box.form.action;
        try {
            const response = await fetch(address, {signal: request.signal});
            const page = new DOMParser().parseFromString(await response.text(), 'text/html');
            const results = page.getElementById('search-results');
            if (response.status === 503 && results) {
                // Too many searches at once: the page says so, instead of showing the stories of the previous words.
                document.getElementById('search-results').replaceWith(results);
                status.textContent = results.textContent.trim();
                shown = null;
                return;
            }
            if (!response.ok || !results) {
                throw new Error('The search answered ' + response.status);
            }
            document.getElementById('search-results').replaceWith(results);
            document.title = page.title;
            // Reloading, sharing and coming back from a story keep the search.
            history.replaceState(null, '', address);
            status.textContent = text ? results.querySelector('h2').textContent : '';
        } catch (e) {
            if (e.name !== 'AbortError') {
                // Offline, or the site is restarting: the next letter or the Search button tries again.
                shown = null;
            }
        }
    };

    const searchSoon = () => {
        clearTimeout(timer);
        timer = setTimeout(search, PAUSE);
    };

    // While Japanese is being put together, the box holds half-finished words; compositionend brings the word.
    box.addEventListener('input', event => event.isComposing || searchSoon());
    box.addEventListener('compositionend', searchSoon);

    box.form.addEventListener('submit', () => {
        clearTimeout(timer);
        request?.abort();
    });
}
