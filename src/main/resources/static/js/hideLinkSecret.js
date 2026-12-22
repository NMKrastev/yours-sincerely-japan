// The secret of an emailed link is in the page's address. The form has it too, so it can leave the address before
// scripts from other sites load.
history.replaceState(null, '', location.pathname);
