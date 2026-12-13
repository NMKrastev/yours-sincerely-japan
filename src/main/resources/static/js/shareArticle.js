// Share button on the article page: the phone/OS share sheet where the browser has one, otherwise copy the link.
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

    document.addEventListener('click', async event => {
        const button = event.target.closest('[data-share-url]');
        if (!button) {
            return;
        }

        const url = new URL(button.dataset.shareUrl, window.location.href).href;
        const title = button.dataset.shareTitle;

        if (navigator.share) {
            try {
                await navigator.share({title, url});
            } catch (e) {
                // Closing the share sheet is not an error.
            }
            return;
        }

        try {
            await copyLink(url);
            showLabel(button, 'Link copied');
        } catch (e) {
            window.prompt('Copy this link:', url);
        }
    });
}
