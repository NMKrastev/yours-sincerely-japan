// The page for writing and editing a story: checks before sending, photo previews, smaller photos,
// and a draft of a new story kept on this device until it is posted.
(() => {
    const form = document.getElementById('story-form');
    const title = document.getElementById('title');
    const content = document.getElementById('content');
    const place = document.getElementById('place');
    const tags = document.getElementById('tags');
    const picker = document.getElementById('uploadImages');
    const send = document.getElementById('story-send');

    const say = (name, message) => document.getElementById(name + '-error').textContent = message;

    // ---- Title length
    const count = document.getElementById('title-count');
    const showCount = () => count.textContent = `${title.value.length} / ${title.maxLength}`;
    title.addEventListener('input', showCount);
    showCount();

    // ---- Draft (new stories only)
    const draftKey = form.dataset.draft;
    const note = document.getElementById('draft-note');
    const storage = {
        read() {
            try {
                return JSON.parse(localStorage.getItem(draftKey));
            } catch (e) {
                return null;
            }
        },
        write(draft) {
            try {
                draft ? localStorage.setItem(draftKey, JSON.stringify(draft)) : localStorage.removeItem(draftKey);
            } catch (e) {
                // Private window or a full disk: writing still works, only without a draft.
            }
        }
    };
    const categories = [...form.querySelectorAll('[name="selected"]')];
    if (draftKey) {
        const draft = storage.read();
        if (draft && !title.value && !content.value) {
            title.value = draft.title;
            content.value = draft.content;
            place.value = draft.place ?? '';
            tags.value = draft.tags ?? '';
            categories.forEach(category => category.checked ||= (draft.categories ?? []).includes(category.value));
            showCount();
            note.hidden = false;
        }
        const keep = () => storage.write(title.value.trim() || content.value.trim()
            ? {title: title.value, content: content.value, place: place.value, tags: tags.value,
                categories: categories.filter(category => category.checked).map(category => category.value)} : null);
        [title, content, place, tags, ...categories].forEach(field => field.addEventListener('input', keep));
        document.getElementById('draft-discard').addEventListener('click', () => {
            title.value = content.value = place.value = tags.value = '';
            categories.forEach(category => category.checked = category.defaultChecked);
            storage.write(null);
            note.hidden = true;
            showCount();
            title.focus();
        });
    }

    // ---- Photos
    const MB = 1024 * 1024;
    const MOST = 9.5 * MB; // the server takes 10 MB in all
    const list = document.getElementById('chosen-photos');
    let chosen = [];
    const descriptions = new Map(); // of the chosen photos: they stay when another one is added or removed
    let preparing = 0;

    const size = () => chosen.reduce((sum, file) => sum + file.size, 0);
    const kept = () => form.querySelectorAll('[name="removePictures"]:not(:checked)').length;
    const tooMuch = () => chosen.length && kept() + chosen.length > 20 ? 'A story can have up to 20 photos. Please remove one or more.'
        : size() > MOST ? `Your photos are ${(size() / MB).toFixed(1)} MB together, and 9.5 MB is the most. Please remove one or more.` : '';

    const showChosen = () => {
        const files = new DataTransfer();
        chosen.forEach(file => files.items.add(file));
        picker.files = files.files;

        list.querySelectorAll('img').forEach(image => URL.revokeObjectURL(image.src));
        list.replaceChildren(...chosen.map((file, index) => {
            const item = document.createElement('li');
            const image = document.createElement('img');
            image.src = URL.createObjectURL(file);
            image.alt = file.name;
            const description = document.createElement('input');
            description.type = 'text';
            description.className = 'form-control form-control-sm';
            description.name = `newDescriptions[${index}]`;
            description.maxLength = 200;
            description.autocomplete = 'off';
            description.placeholder = 'What does it show?';
            description.setAttribute('aria-label', `What ${file.name} shows`);
            description.setAttribute('aria-describedby', 'photos-describe');
            description.value = descriptions.get(file) ?? '';
            description.addEventListener('input', () => descriptions.set(file, description.value));
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'btn btn-sm btn-soft';
            remove.textContent = 'Remove';
            remove.setAttribute('aria-label', `Remove ${file.name}`);
            remove.addEventListener('click', () => {
                chosen.splice(index, 1);
                showChosen();
                say('photos', tooMuch());
                picker.focus();
            });
            item.append(image, description, remove);
            return item;
        }));
    };

    picker.addEventListener('change', async () => {
        const picked = [...picker.files];
        const unreadable = [];
        preparing++;
        send.disabled = true;
        say('photos', '');
        for (const file of picked) {
            try {
                chosen.push(await smallerPhoto(file));
            } catch (e) {
                unreadable.push(file.name);
            }
        }
        preparing--;
        send.disabled = preparing > 0;
        showChosen();
        say('photos', [unreadable.length ? `We can't read ${unreadable.join(', ')}. Please use JPEG, PNG or WebP photos.` : '',
            tooMuch()].filter(Boolean).join(' '));
    });

    // ---- Tags: the same rules as Tags.java
    const tagProblem = () => {
        const typed = new Set(tags.value.split(/[,，、;#\n]+/).map(tag => tag.trim().toLowerCase()).filter(Boolean));
        return typed.size > 5 || [...typed].some(tag => tag.length > 30)
            ? 'Please use at most five tags, each up to 30 characters.' : '';
    };

    // ---- Sending
    let changed = false;
    let sending = false;
    form.addEventListener('input', () => changed = true);
    // A new story has its draft; changes to a posted one would be lost, so the browser asks first.
    window.addEventListener('beforeunload', event => {
        if (changed && !sending && !draftKey) {
            event.preventDefault();
        }
    });

    form.addEventListener('submit', event => {
        if (sending || preparing) {
            event.preventDefault();
            return;
        }
        const problems = [
            ['title', title, title.value.trim() ? '' : 'Please give your story a title.'],
            ['content', content, content.value.trim().length >= 20 ? '' : 'Please write a little more: at least 20 characters.'],
            ['photos', picker, tooMuch()],
            ['selected', form.querySelector('[name="selected"]'),
                form.querySelector('[name="selected"]:checked') ? '' : 'Please choose at least one category.'],
            ['tags', tags, tagProblem()]
        ];
        problems.forEach(([name, field, message]) => {
            say(name, message);
            field.classList.toggle('is-invalid', message !== '' && name !== 'selected');
            message ? field.setAttribute('aria-invalid', 'true') : field.removeAttribute('aria-invalid');
        });
        const first = problems.find(([, , message]) => message);
        if (first) {
            event.preventDefault();
            first[1].focus();
            return;
        }
        sending = true;
        send.disabled = true;
        send.textContent = 'Sending…';
    });

    // Back from the next page: the browser may show this one as it was left.
    const sendLabel = send.textContent;
    window.addEventListener('pageshow', event => {
        if (event.persisted) {
            sending = false;
            send.disabled = false;
            send.textContent = sendLabel;
        }
    });
})();
