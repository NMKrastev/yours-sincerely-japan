// Ties each form message to its field, so screen readers read the two together, and puts the cursor
// in the first field that needs a change. The validate...Form.js scripts only set the is-invalid class.
(() => {
    const isWrong = field => field.classList.contains('is-invalid');
    // A group of checkboxes can't have the focus itself.
    const target = field => field.matches('fieldset') ? field.querySelector('input') : field;

    // The message comes after its field, before the next field.
    const messageOf = field => {
        let next = field.nextElementSibling;
        while (next && !next.matches('.form-control, .form-select, fieldset')) {
            if (next.matches('.invalid-feedback[id]')) {
                return next;
            }
            next = next.nextElementSibling;
        }
        return null;
    };

    document.querySelectorAll('form').forEach(form => {
        const fields = [...form.querySelectorAll('.form-control, .form-select, fieldset')]
            .map(field => ({field, message: messageOf(field)}))
            .filter(({message}) => message);
        if (fields.length === 0) {
            return;
        }

        const update = () => {
            fields.forEach(({field, message}) => {
                const input = target(field);
                const ids = (input.getAttribute('aria-describedby') || '').split(' ')
                    .filter(id => id && id !== message.id);
                if (isWrong(field)) {
                    ids.unshift(message.id);
                }
                ids.length ? input.setAttribute('aria-describedby', ids.join(' ')) : input.removeAttribute('aria-describedby');
                isWrong(field) ? input.setAttribute('aria-invalid', 'true') : input.removeAttribute('aria-invalid');
            });
            const first = fields.find(({field}) => isWrong(field));
            if (first) {
                target(first.field).focus();
            }
        };

        // Runs once after a check, however many fields it changed.
        const observer = new MutationObserver(update);
        fields.forEach(({field}) => observer.observe(field, {attributeFilter: ['class']}));
        update(); // the server may have sent messages with the page
    });
})();
