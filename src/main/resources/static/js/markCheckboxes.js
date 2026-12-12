// Ticks the category the "New article" dialog was opened from.
document.addEventListener('DOMContentLoaded', () => {
    const modal = document.getElementById('createNewPost');
    if (!modal) {
        return;
    }

    modal.addEventListener('show.bs.modal', (event) => {
        const category = event.relatedTarget ? event.relatedTarget.dataset.val : null;
        modal.querySelectorAll('.form-check-input').forEach((checkbox) => {
            checkbox.checked = category != null && checkbox.value === category;
        });
    });
});
