// Makes a big photo smaller before it is sent. Throws when the file isn't a picture the browser can read.
async function smallerPhoto(file) {
    const LONGEST_SIDE = 2000; // pages show at most 1600
    const picture = await createImageBitmap(file);
    if (file.size <= 1024 * 1024) {
        return file;
    }
    const scale = Math.min(1, LONGEST_SIDE / Math.max(picture.width, picture.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(picture.width * scale);
    canvas.height = Math.round(picture.height * scale);
    const context = canvas.getContext('2d');
    context.fillStyle = '#fff';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(picture, 0, 0, canvas.width, canvas.height);
    const blob = await new Promise(done => canvas.toBlob(done, 'image/jpeg', 0.88));
    return blob && blob.size < file.size
        ? new File([blob], file.name.replace(/\.[^.]*$/, '') + '.jpg', {type: 'image/jpeg'}) : file;
}

// Makes the photo chosen in a form smaller right away. "Send" waits for it, and "error" says when it can't be read.
function shrinkChosenPhoto(input, error, send) {
    input.addEventListener('change', async () => {
        error.textContent = '';
        if (!input.files.length) {
            return;
        }
        send.disabled = true;
        try {
            const files = new DataTransfer();
            files.items.add(await smallerPhoto(input.files[0]));
            input.files = files.files;
        } catch (e) {
            input.value = '';
            error.textContent = "We can't read this photo. Please use a JPEG, PNG or WebP photo.";
        }
        send.disabled = false;
    });
}
