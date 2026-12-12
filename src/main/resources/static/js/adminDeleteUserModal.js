// Fills the "Delete user" dialog with the user picked in the admin list.
document.addEventListener('DOMContentLoaded', () => {
    const modal = document.getElementById('deleteUserModal');
    if (!modal) {
        return;
    }
    const form = modal.querySelector('#delete');
    // The address without a user id, kept so each opening starts from it.
    const baseAction = form.getAttribute('action');

    modal.addEventListener('show.bs.modal', (event) => {
        const button = event.relatedTarget;
        modal.querySelector('#username').textContent = button.dataset.username;
        form.setAttribute('action', baseAction + encodeURIComponent(button.dataset.id));
    });
});
