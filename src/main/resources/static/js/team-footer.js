(() => {
    "use strict";
    const trigger = document.getElementById("frwssTeamTrigger");
    const dialog = document.getElementById("frwssTeamDialog");
    const close = document.getElementById("frwssTeamClose");
    const frame = document.getElementById("frwssTeamFrame");
    const status = document.getElementById("frwssTeamStatus");
    if (!trigger || !dialog || !close || !frame || !status) return;

    let controller;
    let documentSource;
    const dismiss = () => {
        if (dialog.open) dialog.close();
    };

    trigger.addEventListener("click", async () => {
        if (dialog.open) return;
        dialog.showModal();
        document.documentElement.classList.add("frwss-team-open");
        status.textContent = "Loading team presentation...";
        status.hidden = false;
        frame.hidden = true;
        const request = new AbortController();
        controller = request;
        try {
            // Isolate the supplied document's Tailwind styles and scripts from the application.
            // srcdoc avoids relaxing Spring Security's existing frame-denial header.
            if (!documentSource) {
                const response = await fetch(frame.dataset.source, { signal: request.signal });
                if (!response.ok) throw new Error("Team presentation could not be loaded");
                documentSource = await response.text();
            }
            if (request.signal.aborted || !dialog.open || controller !== request) return;
            frame.srcdoc = documentSource;
            frame.hidden = false;
            status.hidden = true;
        } catch (error) {
            if (request.signal.aborted) return;
            status.textContent = "The team presentation could not be loaded. Close and try again.";
        }
    });

    close.addEventListener("click", dismiss);
    dialog.addEventListener("click", event => {
        if (event.target !== dialog) return;
        const bounds = dialog.getBoundingClientRect();
        if (event.clientX < bounds.left || event.clientX > bounds.right ||
            event.clientY < bounds.top || event.clientY > bounds.bottom) dismiss();
    });
    dialog.addEventListener("close", () => {
        controller?.abort();
        // Destroy the carousel document so its timers stop while closed.
        frame.removeAttribute("srcdoc");
        frame.hidden = true;
        document.documentElement.classList.remove("frwss-team-open");
        trigger.focus({ preventScroll: true });
    });
    window.addEventListener("message", event => {
        // The sandboxed presentation has an opaque origin. Accept its exact message
        // only from this iframe, never from another window or frame.
        if (event.source === frame.contentWindow && event.data === "frwss-team-close") dismiss();
    });
})();
