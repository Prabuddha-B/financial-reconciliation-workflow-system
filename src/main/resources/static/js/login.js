(() => {
    const form = document.getElementById('loginForm');
    const password = document.getElementById('password');
    const toggle = document.getElementById('togglePassword');
    const eye = document.getElementById('eye');
    const hint = document.getElementById('capsLockHint');
    const button = document.getElementById('loginButton');
    const label = document.getElementById('loginButtonText');
    const status = document.getElementById('loginStatus');
    const icon = document.getElementById('loginIcon');
    const spinner = document.getElementById('loginSpinner');

    function showPassword(visible) {
        password.type = visible ? 'text' : 'password';
        toggle.setAttribute('aria-pressed', String(visible));
        toggle.setAttribute('aria-label', visible ? 'Hide password' : 'Show password');
        eye.classList.toggle('bi-eye', !visible);
        eye.classList.toggle('bi-eye-slash', visible);
    }

    function showPending(pending) {
        button.disabled = pending;
        button.setAttribute('aria-busy', String(pending));
        icon.classList.toggle('d-none', pending);
        spinner.classList.toggle('d-none', !pending);
        label.textContent = pending ? 'Signing in...' : 'Sign In';
        status.textContent = pending ? 'Signing in...' : '';
    }

    toggle.addEventListener('click', () => {
        showPassword(password.type === 'password');
        toggle.classList.add('login-reveal');
    });
    toggle.addEventListener('animationend', () => toggle.classList.remove('login-reveal'));

    for (const input of form.querySelectorAll('.input-group input')) {
        const group = input.closest('.input-group');
        input.addEventListener('input', () => group.classList.add('login-typing'));
        input.addEventListener('blur', () => group.classList.remove('login-typing'));
        group.addEventListener('animationend', event => {
            if (event.target === group) group.classList.remove('login-typing');
        });
    }

    function updateCapsLock(event) {
        hint.hidden = !event.getModifierState('CapsLock');
    }
    password.addEventListener('keydown', updateCapsLock);
    password.addEventListener('keyup', updateCapsLock);
    password.addEventListener('blur', () => { hint.hidden = true; });
    form.addEventListener('submit', event => {
        if (button.disabled) {
            event.preventDefault();
            return;
        }
        showPassword(false);
        showPending(true);
    });
    window.addEventListener('pageshow', () => {
        showPending(false);
        showPassword(false);
    });
})();
