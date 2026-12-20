// Story photos: click one to see it full screen, click again (or Esc) to come back. The left and right
// arrow keys change the photo, in full screen and on the page while the photos are in view. On a phone, swipe; on a
// laptop, slide two fingers sideways on the trackpad.
(() => {
    const photos = document.getElementById('articlePicturesCarousel');
    if (!photos) {
        return;
    }

    // Bootstrap would wait for the first press on an arrow, and swiping would do nothing until then.
    bootstrap.Carousel.getOrCreateInstance(photos);

    // The next photo loads while this one is on the screen, so a swipe never shows an empty frame.
    const images = [...photos.querySelectorAll('.carousel-item img')];
    const loadAfter = index => images[(index + 1) % images.length].loading = 'eager';
    if (images[0].complete) {
        loadAfter(0);
    } else {
        images[0].addEventListener('load', () => loadAfter(0), {once: true});
    }
    photos.addEventListener('slide.bs.carousel', event => loadAfter(event.to));

    // The whole carousel goes full screen, not just the photo, so its arrows and dots come along.
    const screen = photos.requestFullscreen ? browserFullScreen() : windowOverThePage();
    const button = document.getElementById('photos-fullscreen');
    button.hidden = false;
    button.addEventListener('click', enlarge);
    photos.querySelector('.photos-close').addEventListener('click', screen.close);

    photos.classList.add('can-enlarge');

    const resetZoom = zoomPhotos(photos, screen.isOpen);

    // In full screen, fingers zoom (photoZoom.js), so only a mouse click closes it. Older Safaris don't say what clicked.
    let touched = false;
    photos.addEventListener('pointerdown', event => touched = event.pointerType === 'touch', true);
    images.forEach(photo => photo.addEventListener('click', () => {
        if (!screen.isOpen()) {
            enlarge();
        } else if (!touched) {
            screen.close();
        }
    }));

    // The page may have picked a smaller version of the photo. In full screen, and zoomed, the large one is needed;
    // the smaller one stays on the screen until it arrives.
    function enlarge() {
        images.filter(photo => photo.srcset).forEach(photo => photo.sizes = '1600px');
        return screen.open();
    }

    function browserFullScreen() {
        return {
            isOpen: () => document.fullscreenElement === photos,
            open: () => photos.requestFullscreen(),
            close: () => document.exitFullscreen()
        };
    }

    // iPhones only let videos go full screen, so there the photos move to a window that covers the page.
    function windowOverThePage() {
        const viewer = document.createElement('dialog');
        viewer.className = 'photo-viewer';
        viewer.setAttribute('aria-label', 'Photos');

        const place = document.createElement('div');
        photos.before(place);
        place.append(photos, viewer);

        viewer.addEventListener('close', () => {
            resetZoom();
            place.prepend(photos);
            place.style.height = '';
            document.documentElement.classList.remove('photos-open');
            // The phone's Back closes the photos, not the story. Closed in another way, that step is taken here.
            if (history.state?.photosOpen) {
                history.back();
            }
            button.focus({preventScroll: true});
        });
        window.addEventListener('popstate', () => viewer.open && viewer.close());

        return {
            isOpen: () => viewer.open,
            open: () => {
                // Keeps the page from jumping while the photos are away.
                place.style.height = `${place.offsetHeight}px`;
                viewer.append(photos);
                document.documentElement.classList.add('photos-open');
                history.pushState({photosOpen: true}, '');
                viewer.showModal();
            },
            close: () => viewer.close()
        };
    }

    if (images.length > 1) {
        slideWithTrackpad();
    }

    // A slide on the trackpad arrives as many small steps, which go on for up to a second after the fingers are gone.
    // Steps without a pause between them belong together, and one slide changes one photo. A new slide can also begin
    // without a pause: then the steps clearly grow again.
    function slideWithTrackpad() {
        const ENOUGH = 40;
        const PAUSE = 150;
        // As long as one photo fades into the next: Bootstrap doesn't listen until then.
        const FADE = 650;

        let last = -Infinity;
        let fadeFrom = -Infinity;
        let across = 0;
        let upDown = 0;
        let done = false;
        // The photo changes while the slide is still getting faster, so its slowest step counts only after the fastest.
        let fastest = 0;
        let speedingUp = false;
        let slowest = 0;

        photos.addEventListener('slide.bs.carousel', () => fadeFrom = performance.now());

        photos.addEventListener('wheel', event => {
            // With Ctrl it is a zoom.
            if (event.ctrlKey || photos.classList.contains('is-zoomed')) {
                return;
            }
            // Some mice and browsers count in lines, not in dots.
            const unit = event.deltaMode === WheelEvent.DOM_DELTA_PIXEL ? 1 : 20;
            const step = event.deltaX * unit;
            const speed = Math.abs(step);
            const climb = Math.abs(event.deltaY) * unit;
            const now = event.timeStamp;

            // Otherwise the browser would go back a page. Up and down still scrolls this one.
            if (speed > 0 && speed >= climb) {
                event.preventDefault();
            }

            const grows = speed > 3 * climb && (done ? now - fadeFrom > FADE && speed > 2 * slowest + 8
                    : upDown > Math.abs(across) && speed >= 20);
            if (now - last > PAUSE || grows || !done && step * across < 0) {
                across = 0;
                upDown = 0;
                done = false;
            }
            last = now;
            if (done) {
                // A step straight up or down in between says nothing about how fast the slide still is.
                if (speed > climb) {
                    fastest = Math.max(fastest, speed);
                    speedingUp &&= speed > 0.6 * fastest;
                    slowest = speedingUp ? fastest : Math.min(slowest, speed);
                }
                return;
            }

            across += step;
            upDown += climb;
            // Clearly sideways, not a scroll that curves a little.
            if (Math.abs(across) >= ENOUGH && Math.abs(across) > 2 * upDown && now - fadeFrom > FADE) {
                done = true;
                fastest = speed;
                speedingUp = true;
                slowest = speed;
                const carousel = bootstrap.Carousel.getOrCreateInstance(photos);
                across > 0 ? carousel.next() : carousel.prev();
            }
        }, {passive: false});
    }

    const count = document.getElementById('photo-count');
    if (count) {
        const total = images.length;
        photos.addEventListener('slide.bs.carousel', event => count.textContent = `Photo ${event.to + 1} of ${total}`);
    }

    // In view: the middle of the photo is on the screen.
    const inView = () => {
        const box = photos.getBoundingClientRect();
        const middle = box.top + box.height / 2;
        return middle > 0 && middle < window.innerHeight;
    };

    document.addEventListener('keydown', event => {
        if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') {
            return;
        }
        // Bootstrap answers the arrow keys itself when one of the carousel's buttons has the focus.
        // With Alt or Cmd they mean back and forward, and in a comment they move the cursor.
        if (event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey
                || event.target.closest?.('input, textarea, select, .modal')) {
            return;
        }
        if (images.length > 1 && (screen.isOpen() || inView())) {
            event.preventDefault();
            const carousel = bootstrap.Carousel.getOrCreateInstance(photos);
            event.key === 'ArrowLeft' ? carousel.prev() : carousel.next();
        }
    });
})();
