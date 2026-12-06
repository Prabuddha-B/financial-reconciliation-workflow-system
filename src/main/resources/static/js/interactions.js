(() => {
    document.addEventListener('DOMContentLoaded', () => {
        const path = location.pathname.replace(/\/$/, '') || '/';
        document.querySelectorAll('.frwss-nav a[href]').forEach(link => {
            const target = new URL(link.href, location.href).pathname.replace(/\/$/, '') || '/';
            if (link.getAttribute('href') === '#' || !((target === '/' && path === '/') || (target !== '/' && (path === target || path.startsWith(target + '/'))))) return;
            link.classList.add('active');
            link.setAttribute('aria-current', 'page');
            if (link.classList.contains('dropdown-item') && target.includes('/admin/')) {
                link.closest('.dropdown')?.querySelector('.dropdown-toggle')?.classList.add('active');
            }
        });
    });
    document.addEventListener('invalid', event => {
        event.target.classList.add('ui-invalid');
        setTimeout(() => event.target.classList.remove('ui-invalid'), 300);
    }, true);
    document.addEventListener('submit', event => {
        queueMicrotask(() => {
            if (event.defaultPrevented || event.target.method === 'dialog') return;
            const button = event.submitter;
            if (!button || button.disabled || event.target.hasAttribute('onsubmit') || button.querySelector('.ui-loading')) return;
            const spinner = document.createElement('span');
            spinner.className = 'ui-loading';
            spinner.setAttribute('aria-hidden', 'true');
            button.prepend(spinner);
            button.setAttribute('aria-busy', 'true');
        });
    });
    window.addEventListener('pageshow', () => {
        document.querySelectorAll('.ui-loading').forEach(spinner => {
            spinner.parentElement.removeAttribute('aria-busy');
            spinner.remove();
        });
    });
})();