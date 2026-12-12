// An empty comment, new or edited, isn't sent: the form says so and puts the cursor back.
document.querySelectorAll('.comment-form').forEach(form => {
    const words = form.querySelector('textarea');

    form.addEventListener('submit', event => {
        const empty = words.value.trim() === '';
        words.classList.toggle('is-invalid', empty);
        words.toggleAttribute('aria-invalid', empty);
        if (empty) {
            event.preventDefault();
            words.focus();
        }
    });
});
