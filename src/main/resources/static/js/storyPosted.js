// The story is posted, so the draft on this device isn't needed any more.
localStorage.removeItem(document.querySelector('.story-posted').dataset.draft);
