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
    let activeIndex = 0;
    const avatars = document.querySelectorAll(".footer-avatar[data-member]");
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
    const setActive = index => {
        activeIndex = index;
        avatars.forEach(avatar => avatar.classList.toggle("is-active", Number(avatar.dataset.member) === index));
    };
    const dismiss = () => { if (dialog.open) dialog.close(); };

    trigger.addEventListener("click", async () => {
        if (dialog.open) return;
        dialog.showModal();
        document.documentElement.classList.add("frwss-team-open");
        trigger.setAttribute("aria-expanded", "true");
        close.focus({ preventScroll: true });
        status.textContent = "Loading team presentation...";
        status.hidden = false;
        frame.hidden = true;
        const request = new AbortController();
        controller = request;
        try {
            // Keep the supplied Tailwind document isolated from authenticated application content.
            if (!documentSource) {
                const response = await fetch(frame.dataset.source, { signal: request.signal });
                if (!response.ok) throw new Error("Team presentation could not be loaded");
                documentSource = await response.text();
            }
            if (request.signal.aborted || !dialog.open || controller !== request) return;
            frame.srcdoc = documentSource.replace("Number('0' /* FRWSS_INITIAL_INDEX */)", String(activeIndex));
            frame.hidden = false;
            status.hidden = true;
            setActive(activeIndex);
        } catch (error) {
            if (!request.signal.aborted) status.textContent = "The team presentation could not be loaded. Close and try again.";
        }
    });

    close.addEventListener("click", dismiss);
    dialog.addEventListener("close", () => {
        controller?.abort();
        frame.removeAttribute("srcdoc");
        frame.hidden = true;
        document.documentElement.classList.remove("frwss-team-open");
        trigger.setAttribute("aria-expanded", "false");
        trigger.focus({ preventScroll: true });
    });

    // The iframe origin is opaque; validate its source and the precise message payload.
    window.addEventListener("message", event => {
        if (event.source !== frame.contentWindow || !dialog.open) return;
        if (event.data === "frwss-team-close") dismiss();
        else if (event.data?.type === "frwss-team-active" &&
                Number.isInteger(event.data.index) && event.data.index >= 0 && event.data.index < 4) {
            setActive(event.data.index);
        }
    });

    [trigger, close].forEach(button => button.addEventListener("pointermove", event => {
        if (reducedMotion.matches) return;
        const rect = button.getBoundingClientRect();
        if (!rect.width || !rect.height) return;
        button.style.setProperty("--mx", ((event.clientX - rect.left) / rect.width * 100).toFixed(1) + "%");
        button.style.setProperty("--my", ((event.clientY - rect.top) / rect.height * 100).toFixed(1) + "%");
    }));
    const github = document.querySelector(".frwss-footer > .footer-layout .footer-github");
    if (github) {
        github.addEventListener("pointermove", event => {
            if (reducedMotion.matches || event.pointerType !== "mouse") return;
            const rect = github.getBoundingClientRect();
            const x = (event.clientX - rect.left - rect.width / 2) * .28;
            const y = (event.clientY - rect.top - rect.height / 2) * .28;
            github.style.transform = `translate(${x.toFixed(1)}px, ${(y-3).toFixed(1)}px) scale(1.08)`;
        });
        github.addEventListener("pointerleave", () => github.style.transform = "");
    }
})();
