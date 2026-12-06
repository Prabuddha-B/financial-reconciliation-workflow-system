/**
 * FRWSS theme toggle (light/dark), backed by Bootstrap 5.3's
 * data-bs-theme attribute and persisted in localStorage.
 */
(function () {
    var STORAGE_KEY = 'frwss-theme';

    function getPreferredTheme() {
        var stored; try { stored = localStorage.getItem(STORAGE_KEY); } catch (error) {}
        if (stored === 'light' || stored === 'dark') return stored;
        return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
    }

    function applyTheme(theme) {
        document.documentElement.setAttribute('data-bs-theme', theme);
        document.querySelectorAll('.theme-toggle-btn').forEach(function (button) { button.setAttribute('aria-checked', String(theme === 'dark')); button.title = theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'; });
    }

    applyTheme(getPreferredTheme());

    window.toggleFrwssTheme = function () {
        var next = document.documentElement.getAttribute('data-bs-theme') === 'dark' ? 'light' : 'dark';
        document.documentElement.classList.add('theme-changing');
        applyTheme(next);
        setTimeout(function () { document.documentElement.classList.remove('theme-changing'); }, 300);
        try { localStorage.setItem(STORAGE_KEY, next); } catch (error) {}
    };
})();