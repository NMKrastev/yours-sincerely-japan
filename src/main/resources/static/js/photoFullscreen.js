// Story photos: click one to see it full screen, click again (or Esc) to come back.
// The whole carousel goes full screen, not just the photo, so its arrows and dots come along.
(() => {
    const photos = document.getElementById('articlePicturesCarousel');
    if (!photos?.requestFullscreen) {
        return;
    }

    photos.querySelectorAll('.carousel-item img').forEach(photo => photo.addEventListener('click', () => {
        if (document.fullscreenElement) {
            document.exitFullscreen();
        } else {
            photos.requestFullscreen();
        }
    }));

    document.addEventListener('keydown', event => {
        // Bootstrap answers the arrow keys itself when one of the carousel's buttons has the focus.
        if (document.fullscreenElement !== photos || event.defaultPrevented) {
            return;
        }
        if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
            event.preventDefault();
            const carousel = bootstrap.Carousel.getOrCreateInstance(photos);
            event.key === 'ArrowLeft' ? carousel.prev() : carousel.next();
        }
    });
})();
