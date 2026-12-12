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
