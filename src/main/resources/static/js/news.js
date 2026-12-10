// Links come from an outside news API: only web addresses are allowed, never javascript: or data: links.
function safeLink(url) {
    try {
        const parsed = new URL(url, window.location.href);
        return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : '#';
    } catch (e) {
        return '#';
    }
}

function loadNews() {

    let articleContainer = document.getElementById('news-article-container');

    articleContainer.innerHTML = '';

    fetch('/japan/api/news')
        .then(response => response.json())
        .then(json => json.forEach(news => {

            let article = document.createElement("article");
            article.style.flex = 'flex: 1 1 15%';

            let h4 = document.createElement("h4");
            h4.classList.add('article-title');
            h4.style.fontSize = '18px';

            let a = document.createElement('a');
            a.setAttribute('href', safeLink(news.newsUrl));
            a.setAttribute('target', '_blank');
            a.setAttribute('rel', 'noopener noreferrer');

            /*let pPublished = document.createElement('p');
            pPublished.classList.add('posted-by', 'pt-2');
            pPublished.style.fontSize = '12px';*/

            let divContent = document.createElement('div')
            divContent.classList.add('article-content');

            let divText = document.createElement('div')
            divText.classList.add('article-text')

            let pText = document.createElement('p');

            let aReadMore = document.createElement('a');
            aReadMore.setAttribute('href', safeLink(news.newsUrl));
            aReadMore.setAttribute('target', '_blank');
            aReadMore.setAttribute('rel', 'noopener noreferrer');
            aReadMore.textContent = 'Read More.';
            aReadMore.style.fontSize = '12px';

            let img = document.createElement('img');
            img.setAttribute('src', news.imageUrl);
            img.classList.add('article-img')


            a.textContent = news.title;
            //pPublished.textContent = 'Published on: ' + news.createdOn.replace('T', " at ");
            // Some news has no description (saved since the null-description fix): show just the link then.
            const description = (news.description || '').trim();
            pText.textContent = description === ''
                ? ''
                : description.concat(description.charAt(description.length - 1) === '.' ? '..' : '...');
            pText.appendChild(aReadMore);
            divText.appendChild(pText);
            if (news.imageUrl !== null) {
                    divText.appendChild(img);
            } else {
                    img.setAttribute('src', '/images/news.jpg');
                    divText.appendChild(img);
            }
            divContent.appendChild(divText);
            h4.appendChild(a);
            article.appendChild(h4);
            //article.appendChild(pPublished);
            article.appendChild(divContent);

            articleContainer.appendChild(article);
        }));
}

loadNews();