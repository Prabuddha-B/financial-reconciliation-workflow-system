(() => {
    'use strict';
    let queue = Promise.resolve();
    function show(message, confirmation) {
        const result = queue.then(() => new Promise(resolve => {
            const previous = document.activeElement;
            const dialog = document.createElement('dialog');
            dialog.className = 'frwss-dialog';
            dialog.setAttribute('aria-labelledby', 'dialog-title');
            dialog.setAttribute('aria-describedby', 'dialog-message');
            dialog.innerHTML = '<form method="dialog"><h2 id="dialog-title"></h2><p id="dialog-message"></p><div class="dialog-actions"><button value="cancel">Cancel</button><button value="accept" class="dialog-accept"></button></div></form>';
            dialog.querySelector('h2').textContent = confirmation ? 'Confirm action' : 'Check your details';
            dialog.querySelector('p').textContent = message;
            const cancel = dialog.querySelector('[value="cancel"]');
            const accept = dialog.querySelector('[value="accept"]');
            cancel.hidden = !confirmation;
            accept.textContent = confirmation ? (/deactivate/i.test(message) ? 'Deactivate' : /activate/i.test(message) ? 'Activate' : /disable/i.test(message) ? 'Disable user' : /enable/i.test(message) ? 'Enable user' : /new entry/i.test(message) ? 'Start new entry' : 'Continue') : 'Got it';
            if (confirmation && /delete|disable|deactivate|lost/i.test(message)) {
                dialog.classList.add('is-destructive');
                if (/delete/i.test(message)) accept.textContent = 'Delete';
            }
            dialog.addEventListener('close', () => {
                const accepted = dialog.returnValue === 'accept';
                dialog.remove();
                if (previous?.isConnected) previous.focus();
                resolve(accepted);
            }, { once: true });
            document.body.append(dialog);
            dialog.showModal();
            (confirmation ? cancel : accept).focus();
        }));
        queue = result.catch(() => {});
        return result;
    }
    window.frwssDialogs = { notify: message => show(message, false), ask: message => show(message, true) };
    const approved = new WeakSet();
    const pending = new WeakSet();
    document.addEventListener('submit', async event => {
        const form = event.target;
        if (approved.delete(form)) return;
        const trigger = event.submitter;
        const message = trigger?.dataset.confirm || form.dataset.confirm;
        if (!message) return;
        event.preventDefault();
        if (pending.has(form)) return;
        pending.add(form);
        try {
            if (await show(message, true)) {
                approved.add(form);
                try { form.requestSubmit(trigger || undefined); }
                finally { approved.delete(form); }
            }
        } finally { pending.delete(form); }
    });
    document.addEventListener('click', async event => {
        const link = event.target.closest('a[data-confirm]');
        if (!link) return;
        event.preventDefault();
        if (pending.has(link)) return;
        pending.add(link);
        try { if (await show(link.dataset.confirm, true)) window.location.assign(link.href); }
        finally { pending.delete(link); }
    });
})();
