// Please see documentation at https://learn.microsoft.com/aspnet/core/client-side/bundling-and-minification
// for details on configuring this project to bundle and minify static web assets.

// Write your JavaScript code.

(() => {
    const supportedThemes = ["blue-dark", "blue-light", "purple-dark", "purple-light", "green-dark", "green-light"];
    const labels = {
        "blue-dark": "Blue · Dark",
        "blue-light": "Blue · Light",
        "purple-dark": "Purple · Dark",
        "purple-light": "Purple · Light",
        "green-dark": "Green · Dark",
        "green-light": "Green · Light"
    };

    function applyTheme(theme) {
        if (!supportedThemes.includes(theme)) return;
        document.documentElement.dataset.theme = theme;
        try { localStorage.setItem("mygamelist-theme", theme); } catch { }

        document.querySelectorAll("[data-theme-choice]").forEach(button => {
            const selected = button.dataset.themeChoice === theme;
            button.setAttribute("aria-pressed", selected ? "true" : "false");
            button.classList.toggle("is-selected", selected);
        });

        const status = document.getElementById("themeStatus");
        if (status) status.textContent = `Selected: ${labels[theme]}`;
    }

    const currentTheme = document.documentElement.dataset.theme || "blue-dark";
    applyTheme(currentTheme);
    document.querySelectorAll("[data-theme-choice]").forEach(button => {
        button.addEventListener("click", () => applyTheme(button.dataset.themeChoice));
    });
})();
