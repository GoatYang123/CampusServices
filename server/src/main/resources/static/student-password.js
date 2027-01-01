"use strict";

// Shared by the main site and the standalone GPA login.
window.CampusPassword = (() => {
    const banner = document.querySelector("#password-banner");
    const menu = document.querySelector("#account-password-button");
    const dialog = document.querySelector("#password-dialog");
    const form = document.querySelector("#password-form");
    const current = form.elements.currentPassword;
    const error = document.querySelector("#password-error");
    const submit = form.querySelector("[type=submit]");
    let student = null;
    let send;
    let saved;

    function bind(api, onSaved) {
        send = api;
        saved = onSaved;
    }

    function sync(session) {
        const next = session?.role === "student" ? session : null;
        if (dialog.open && (student?.name !== next?.name || student?.hasPassword !== next?.hasPassword)) {
            dialog.close();
        }
        student = next;
        banner.classList.toggle("hidden", student?.hasPassword !== false);
        if (menu) {
            menu.classList.toggle("hidden", !student);
            menu.firstElementChild.textContent = student?.hasPassword ? "Change password" : "Set password";
            menu.lastElementChild.textContent = student?.hasPassword ? "修改密码" : "设置密码";
        }
    }

    function open() {
        if (!student || dialog.open) return;
        const change = student.hasPassword;
        form.reset();
        error.textContent = "";
        current.disabled = !change;
        current.required = change;
        current.classList.toggle("hidden", !change);
        current.labels[0].classList.toggle("hidden", !change);
        document.querySelector("#password-title").textContent = change ? "修改密码 / Change password" : "设置密码 / Set password";
        document.querySelector("#password-owner").textContent = student.name;
        form.elements.username.value = student.name;
        dialog.showModal();
        (change ? current : form.elements.newPassword).focus();
    }

    function validate(password, confirmation) {
        if (!password.trim()) throw new Error("Choose a password with more than spaces. / 密码不能全为空格");
        if (password !== confirmation) throw new Error("Passwords do not match. / 两次输入的密码不一致");
    }

    banner.addEventListener("click", open);
    document.querySelector("#close-password").addEventListener("click", () => dialog.close());
    dialog.addEventListener("close", () => form.reset());
    dialog.addEventListener("click", event => {
        if (event.target === dialog) dialog.close();
    });
    form.addEventListener("submit", async event => {
        event.preventDefault();
        if (!student || submit.disabled) return;
        error.textContent = "";
        submit.disabled = true;
        try {
            const password = form.elements.newPassword.value;
            validate(password, form.elements.confirmPassword.value);
            const updated = await send("/api/auth/student/password", {
                method: "POST",
                body: JSON.stringify({ currentPassword: current.value, newPassword: password })
            });
            dialog.close();
            saved(updated);
        } catch (failure) {
            error.textContent = failure.message;
        } finally {
            submit.disabled = false;
        }
    });
    return { bind, sync, open, validate };
})();
