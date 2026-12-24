// News sites sometimes remove or block their pictures: show ours instead of a broken one.
document.querySelectorAll('.news-list .story-card-photo').forEach(picture => {
    const showOurs = () => picture.src = '/images/news.svg';
    if (picture.complete && picture.naturalWidth === 0) {
        showOurs();
    } else {
        picture.addEventListener('error', showOurs, {once: true});
    }
});
