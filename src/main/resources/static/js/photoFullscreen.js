// Story photos: click one to see it full screen, click again (or Esc) to come back. The left and right
// arrow keys change the photo, in full screen and on the page while the photos are in view.
(() => {
    const photos = document.getElementById('articlePicturesCarousel');
    if (!photos) {
        return;
    }

    // The whole carousel goes full screen, not just the photo, so its arrows and dots come along.
    if (photos.requestFullscreen) {
        const button = document.getElementById('photos-fullscreen');
        button.hidden = false;
        button.addEventListener('click', () => photos.requestFullscreen());

        photos.classList.add('can-enlarge');
        photos.querySelectorAll('.carousel-item img').forEach(photo => photo.addEventListener('click', () => {
            if (document.fullscreenElement) {
                document.exitFullscreen();
            } else {
                photos.requestFullscreen();
            }
        }));
    }

    const count = document.getElementById('photo-count');
    if (count) {
        const total = photos.querySelectorAll('.carousel-item').length;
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
        if (photos.querySelectorAll('.carousel-item').length > 1 && (document.fullscreenElement === photos || inView())) {
            event.preventDefault();
            const carousel = bootstrap.Carousel.getOrCreateInstance(photos);
            event.key === 'ArrowLeft' ? carousel.prev() : carousel.next();
        }
    });
})();
