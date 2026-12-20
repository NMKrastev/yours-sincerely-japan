// Links come from an outside news API: only web addresses are allowed, never javascript: or data: links.
function safeLink(url) {
    try {
        const parsed = new URL(url, window.location.href);
        return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : '#';
    } catch (e) {
        return '#';
    }
}

function newsCard(news) {

    const article = document.createElement('article');
    article.classList.add('story-card');

    const img = document.createElement('img');
    img.classList.add('story-card-photo');
    img.alt = '';
    img.loading = 'lazy';
    // The picture comes from the news site itself, which needn't learn that its visitor is here (see the privacy policy).
    img.referrerPolicy = 'no-referrer';
    img.src = news.imageUrl ? news.imageUrl : '/images/news.svg';
    // News sites sometimes remove or block their pictures: show ours instead of a broken one.
    img.addEventListener('error', () => { img.src = '/images/news.svg'; }, {once: true});

    const link = document.createElement('a');
    link.href = safeLink(news.newsUrl);
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    link.textContent = news.title;

    const title = document.createElement('h2');
    title.classList.add('story-card-title', 'fs-5');
    title.appendChild(link);

    const text = document.createElement('div');
    text.classList.add('story-card-text');
    text.appendChild(title);

    // Some news has no description (saved since the null-description fix): show just the title then.
    const description = (news.description || '').trim();
    if (description !== '') {
        const excerpt = document.createElement('p');
        excerpt.classList.add('story-card-excerpt');
        excerpt.textContent = description.replace(/\.+$/, '') + '…';
        text.appendChild(excerpt);
    }

    article.append(img, text);
    return article;
}

function loadNews() {

    const container = document.getElementById('news-article-container');

    // Always on the page, so screen readers read out what it says.
    const note = document.getElementById('news-note');
    const say = (message) => note.textContent = message;
    const show = (news) => {
        container.replaceChildren(...news.map(newsCard));
        note.remove();
    };

    fetch('/japan/api/news')
        .then(response => {
            if (!response.ok) {
                throw new Error('News answered ' + response.status);
            }
            return response.json();
        })
        .then(json => json.length === 0
            ? say('No news right now. Please come back a little later.')
            : show(json))
        .catch(() => say('The news could not be loaded. Please try again in a few minutes.'));
}

loadNews();
