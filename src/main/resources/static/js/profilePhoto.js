// The profile picture on the sign-up page and on My profile: a big photo is made smaller before it is sent.
(() => {
    const photo = document.getElementById('formFile');
    shrinkChosenPhoto(photo, document.getElementById('photo-error'), photo.form.querySelector('.btn-primary'));
})();
