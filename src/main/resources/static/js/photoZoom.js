// Zooming a photo in full screen on a phone: pinch, or tap twice, and drag to look around. The browser's own zoom
// doesn't work there. While a photo is zoomed, a swipe moves it instead of showing the next one.
// Returns what puts the photo back to its normal size.
function zoomPhotos(photos, isOpen) {
    const MOST = 5;
    const DOUBLE_TAP = 2.5;

    const fingers = new Map();
    let photo = null;
    let scale = 1;
    let x = 0;
    let y = 0;
    let zooming = false;
    let start = null;
    let lastTap = null;

    const show = () => {
        // The photo may not leave its place empty: its edge stops at the edge of the screen.
        const fit = Math.min(photo.offsetWidth / photo.naturalWidth, photo.offsetHeight / photo.naturalHeight);
        const spareX = Math.max(0, (photo.naturalWidth * fit * scale - photo.offsetWidth) / 2);
        const spareY = Math.max(0, (photo.naturalHeight * fit * scale - photo.offsetHeight) / 2);
        x = Math.min(spareX, Math.max(-spareX, x));
        y = Math.min(spareY, Math.max(-spareY, y));
        photo.style.transform = `translate(${x}px, ${y}px) scale(${scale})`;
        photos.classList.toggle('is-zoomed', scale > 1);
    };

    const reset = () => {
        if (photo) {
            photo.style.transform = '';
        }
        photos.classList.remove('is-zoomed');
        photo = null;
        scale = 1;
        x = 0;
        y = 0;
    };

    // Zooms around a point, so what is under the fingers stays under them.
    const zoomTo = (wanted, from, to = from) => {
        photo ??= photos.querySelector('.carousel-item.active img');
        if (!photo.naturalWidth) {
            return;
        }
        const middleX = window.innerWidth / 2;
        const middleY = window.innerHeight / 2;
        const next = Math.min(MOST, Math.max(1, wanted));
        x = to.x - middleX - (from.x - middleX - x) * next / scale;
        y = to.y - middleY - (from.y - middleY - y) * next / scale;
        scale = next;
        show();
    };

    const spread = () => {
        const [a, b] = [...fingers.values()];
        return {x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, distance: Math.hypot(a.x - b.x, a.y - b.y) || 1};
    };

    const point = event => ({x: event.clientX, y: event.clientY});

    // Opened while the page itself was zoomed: the fingers belong to the browser until the page is back to normal,
    // otherwise the close button could stay out of reach.
    const isPageZoomed = () => (window.visualViewport?.scale ?? 1) > 1.01;
    const notePageZoom = () => photos.classList.toggle('is-page-zoomed', isPageZoomed());
    window.visualViewport?.addEventListener('resize', notePageZoom);
    notePageZoom();

    // Listens before Bootstrap does, and keeps from it what isn't a swipe to the next photo.
    const listen = (type, handle) => photos.addEventListener(type, event => {
        if (event.pointerType === 'touch' && (isOpen() && !isPageZoomed() || fingers.size > 0)) {
            zooming ||= scale > 1;
            handle(event);
            zooming ||= scale > 1;
            if (zooming) {
                event.stopPropagation();
            }
            // Over only when the last finger is up, so that lifting it doesn't count as a swipe.
            zooming &&= fingers.size > 0;
        }
    }, true);

    listen('pointerdown', event => {
        if (event.target.closest('.photos-close')) {
            return;
        }
        fingers.set(event.pointerId, point(event));
        start = fingers.size === 1 ? {...point(event), time: event.timeStamp} : null;
        zooming ||= fingers.size > 1;
    });

    listen('pointermove', event => {
        const before = fingers.get(event.pointerId);
        if (!before) {
            return;
        }
        if (fingers.size === 2) {
            const was = spread();
            fingers.set(event.pointerId, point(event));
            const is = spread();
            zoomTo(scale * is.distance / was.distance, was, is);
        } else {
            fingers.set(event.pointerId, point(event));
            if (fingers.size === 1 && scale > 1) {
                x += event.clientX - before.x;
                y += event.clientY - before.y;
                show();
            }
        }
    });

    const isTap = event => start && event.type === 'pointerup' && !event.target.closest('button')
        && event.timeStamp - start.time < 300 && Math.hypot(event.clientX - start.x, event.clientY - start.y) < 12;

    const lift = event => {
        if (!fingers.delete(event.pointerId)) {
            return;
        }
        if (isTap(event)) {
            const again = lastTap && event.timeStamp - lastTap.time < 350
                && Math.hypot(event.clientX - lastTap.x, event.clientY - lastTap.y) < 40;
            lastTap = again ? null : {...point(event), time: event.timeStamp};
            if (again) {
                scale > 1 ? reset() : zoomTo(DOUBLE_TAP, point(event));
            }
        } else {
            lastTap = null;
        }
        if (fingers.size === 0 && scale < 1.05) {
            reset();
        }
    };
    listen('pointerup', lift);
    listen('pointercancel', lift);

    photos.addEventListener('slide.bs.carousel', reset);
    window.addEventListener('resize', reset);
    document.addEventListener('fullscreenchange', reset);

    return reset;
}
