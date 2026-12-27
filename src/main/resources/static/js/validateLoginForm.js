function validateLoginForm(event) {

    let isValid = true;

    let emailInput = document.getElementById('email');
    let emailValue = emailInput.value.trim();
    let emailAlert = document.getElementById('email-alert');
    let emailRegex = /^(([^<>()\[\]\\.,;:\s@"]+(\.[^<>()\[\]\\.,;:\s@"]+)*)|(".+"))@((\[[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}])|(([a-zA-Z\-0-9]+\.)+[a-zA-Z]{2,}))$/;
    let smallEmail = document.getElementById('email-error');

    if (!smallEmail) {
        smallEmail = document.createElement('small');
        smallEmail.setAttribute('id', 'email-error');
    }

    emailInput.classList.remove('is-invalid');
    emailAlert.innerHTML = '';

    if (!emailRegex.test(emailValue)) {
        isValid = false;
        smallEmail.textContent = 'Enter a valid email address.';
        emailInput.classList.add('is-invalid');
        emailAlert.appendChild(smallEmail);
        event.preventDefault();
    }

    let passwordInput = document.getElementById('password');
    let passwordValue = passwordInput.value;
    let passwordAlert = document.getElementById('password-alert');
    let smallPassword = document.getElementById('password-error');

    if (!smallPassword) {
        smallPassword = document.createElement('small');
        smallPassword.setAttribute('id', 'password-error');
    }

    passwordInput.classList.remove('is-invalid');
    passwordAlert.innerHTML = '';

    // Only whether there is one. The rules are for choosing a password.
    if (passwordValue === '') {
        isValid = false;
        smallPassword.textContent = 'Enter your password.';
        passwordInput.classList.add('is-invalid');
        passwordAlert.appendChild(smallPassword);
    }

    if (isValid) {
        return true;
    }

    event.preventDefault();
}

document.getElementById('login-form')?.addEventListener('submit', validateLoginForm);