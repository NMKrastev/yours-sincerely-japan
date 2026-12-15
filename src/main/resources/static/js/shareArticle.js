// Share button on the article page. On a phone or tablet: the phone's own share sheet. On a computer, and
// where there is no share sheet: a small menu with Facebook, X and Copy link. These are plain links, so
// Facebook and X see nothing of the site until the reader chooses one.
// It listens on the whole page, because inPlace.js replaces the button together with the ones next to it.
{
    const showLabel = (button, text) => {
        const label = button.querySelector('.share-label');
        label.textContent = text;
        setTimeout(() => label.textContent = 'Share', 2000);
    };

    const copyLink = async url => {
        if (navigator.clipboard && window.isSecureContext) {
            try {
                await navigator.clipboard.writeText(url);
                return;
            } catch (e) {
                // Permission refused: try the older way below.
            }
        }
        // Older browsers and plain-http sites have no clipboard API.
        const field = document.createElement('textarea');
        field.value = url;
        field.setAttribute('readonly', '');
        field.style.position = 'fixed';
        field.style.opacity = '0';
        document.body.appendChild(field);
        field.select();
        const copied = document.execCommand('copy');
        field.remove();
        if (!copied) {
            throw new Error('copy failed');
        }
    };

    const shareTarget = button => ({
        url: new URL(button.dataset.shareUrl, window.location.href).href,
        title: button.dataset.shareTitle
    });

    // A touch screen with a share sheet. Some computers have one too, but without Facebook or X in it.
    const usesShareSheet = () => !!navigator.share && window.matchMedia('(pointer: coarse)').matches;

    const openMenu = () => document.querySelector('.share-menu.show');

    const closeMenu = (returnFocus) => {
        const menu = openMenu();
        if (!menu) {
            return;
        }
        menu.classList.remove('show');
        const button = menu.parentElement.querySelector('[data-share-url]');
        button.setAttribute('aria-expanded', 'false');
        if (returnFocus) {
            button.focus();
        }
    };

    const toggleMenu = button => {
        const menu = button.parentElement.querySelector('.share-menu');
        if (menu.classList.contains('show')) {
            closeMenu(false);
            return;
        }
        const {url, title} = shareTarget(button);
        menu.querySelector('[data-share-to="facebook"]').href =
            'https://www.facebook.com/sharer/sharer.php?u=' + encodeURIComponent(url);
        menu.querySelector('[data-share-to="x"]').href =
            'https://x.com/intent/post?text=' + encodeURIComponent(title) + '&url=' + encodeURIComponent(url);
        menu.classList.add('show');
        button.setAttribute('aria-expanded', 'true');
        menu.querySelector('.dropdown-item').focus();
    };

    document.addEventListener('click', async event => {
        const item = event.target.closest('.share-menu [data-share-to]');
        if (item) {
            const button = item.closest('.share-article').querySelector('[data-share-url]');
            closeMenu(false);
            if (item.dataset.shareTo === 'copy') {
                const {url} = shareTarget(button);
                button.focus();
                try {
                    await copyLink(url);
                    showLabel(button, 'Link copied');
                } catch (e) {
                    window.prompt('Copy this link:', url);
                }
            }
            return;
        }

        const button = event.target.closest('[data-share-url]');
        if (!button) {
            // A click anywhere else closes the menu.
            closeMenu(false);
            return;
        }

        if (usesShareSheet()) {
            const {url, title} = shareTarget(button);
            try {
                await navigator.share({title, url});
            } catch (e) {
                // Closing the share sheet is not an error.
            }
            return;
        }

        toggleMenu(button);
    });

    // Escape closes the menu, and the arrow keys move through it.
    document.addEventListener('keydown', event => {
        const menu = openMenu();
        if (!menu) {
            return;
        }
        if (event.key === 'Escape') {
            closeMenu(true);
            return;
        }
        if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            const items = [...menu.querySelectorAll('.dropdown-item')];
            const at = items.indexOf(document.activeElement);
            const next = event.key === 'ArrowDown' ? at + 1 : at - 1;
            items[(next + items.length) % items.length].focus();
            event.preventDefault();
        }
    });

    // Tabbing out of the menu closes it.
    document.addEventListener('focusin', event => {
        const menu = openMenu();
        if (menu && !menu.parentElement.contains(event.target)) {
            closeMenu(false);
        }
    });
}
