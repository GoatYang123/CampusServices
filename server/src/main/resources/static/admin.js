"use strict";

const adminState = { csrf: "", panel: "students", students: [], name: null, superAdmin: false };
let adminSessionMonitor = null;
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

async function api(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = { "Accept": "application/json", ...(options.headers || {}) };
    if (options.body && !(options.body instanceof FormData)) headers["Content-Type"] = "application/json";
    if (method !== "GET" && adminState.csrf) headers["X-CSRF-Token"] = adminState.csrf;
    const response = await fetch(path, { ...options, method, headers, credentials: "same-origin" });
    const body = await response.json().catch(() => ({ success: false, message: "Unrecognized server response / 服务器返回了无法识别的内容" }));
    if (!response.ok || !body.success) {
        const error = new Error(body.message || "Request failed / 请求失败");
        error.status = response.status;
        throw error;
    }
    return body.data;
}

function toast(message, error = false) {
    const element = $("#admin-toast");
    element.textContent = message;
    element.classList.toggle("error", error);
    element.classList.add("show");
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => element.classList.remove("show"), 3600);
}

function handleError(error) {
    if (error.status === 401) showAdminLogin("Your session has expired. Please sign in again. / 登录状态已失效，请重新登录");
    toast(error.message, true);
}

function showAdminLogin(message = "") {
    clearInterval(adminSessionMonitor);
    adminSessionMonitor = null;
    adminState.name = null;
    adminState.superAdmin = false;
    $(".skin-settings-card")?.classList.add("hidden");
    $("#admin-app-view").classList.add("hidden");
    $("#admin-login-view").classList.remove("hidden");
    $("#admin-login-error").textContent = message;
}

async function showAdminApp(session) {
    adminState.name = session.name;
    adminState.superAdmin = session.superAdmin === true;
    // 所有白名单管理员均可使用皮肤配置。
    $(".skin-settings-card")?.classList.toggle("hidden", !adminState.superAdmin);
    $("#admin-login-view").classList.add("hidden");
    $("#admin-app-view").classList.remove("hidden");
    CampusMotion.segmented($(".admin-tabs"), $(".admin-tabs .tab.active"), false);
    await Promise.all([loadSummary(), loadSettings(), loadStudents(), loadTeacherList()]);
    startAdminSessionMonitor();
}

function startAdminSessionMonitor() {
    clearInterval(adminSessionMonitor);
    adminSessionMonitor = setInterval(async () => {
        const currentName = adminState.name;
        if (!currentName) return;
        try {
            const session = await api("/api/auth/admin/session");
            adminState.csrf = session.csrfToken || adminState.csrf;
            if (session.role !== "admin" || session.name !== currentName) {
                adminState.csrf = "";
                showAdminLogin("This account signed in on another device. You have been signed out. / 该账号已在其他设备登录，你已掉线");
            }
        } catch (error) {
            // 网络暂时不可用时保留当前页面，下次继续检查。
        }
    }, 10000);
}

async function loadSummary() {
    const summary = await api("/api/admin/summary");
    $("#admin-review-count").textContent = summary.reviewCount;
    $("#admin-pending-count").textContent = summary.pendingCount;
    $("#admin-played-count").textContent = summary.playedCount;
    $("#admin-student-count").textContent = summary.studentCount;
    $("#roster-count").textContent = summary.studentCount;
}

function formatTime(value) {
    if (!value) return "—";
    return new Intl.DateTimeFormat("en-GB", { year: "numeric", month: "short", day: "2-digit", hour: "2-digit", minute: "2-digit", hour12: false }).format(new Date(value));
}

function cell(text, className = "") {
    const td = document.createElement("td");
    if (className) td.className = className;
    td.textContent = text ?? "";
    return td;
}

function actionButton(label, className, handler, chineseLabel = "") {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `table-button ${className || ""}`.trim();
    button.textContent = label;
    if (chineseLabel) {
        button.dataset.zh = chineseLabel;
        button.setAttribute("aria-label", `${label} / ${chineseLabel}`);
    }
    button.addEventListener("click", () => handler(button));
    return button;
}

function studentAccessCell(english, chinese, granted) {
    const td = document.createElement("td");
    const badge = document.createElement("span");
    badge.className = `access-badge${granted ? " granted" : ""}`;
    const primary = document.createElement("span");
    primary.textContent = english;
    const secondary = document.createElement("small");
    secondary.textContent = chinese;
    badge.append(primary, secondary);
    td.append(badge);
    return td;
}

function statusElement(song) {
    const status = document.createElement("span");
    let state = "review";
    let text = "Pending review / 待审核";
    if (song.reviewStatus === "REJECTED") {
        state = "rejected";
        text = "Rejected / 已拒绝";
    } else if (song.reviewStatus === "APPROVED" && song.played) {
        state = "played";
        text = "Played / 已播放";
    } else if (song.reviewStatus === "APPROVED") {
        state = "approved";
        text = "Up Next / 待播放";
    }
    status.className = `table-status ${state}`;
    status.textContent = text;
    return status;
}

function songRow(song) {
    const row = document.createElement("tr");
    row.dataset.songId = song.id;
    const songCell = document.createElement("td");
    const title = document.createElement("strong");
    title.textContent = song.songName;
    const artist = document.createElement("small");
    artist.textContent = song.artist;
    songCell.append(title, artist);
    const student = document.createElement("td");
    const name = document.createElement("strong");
    name.textContent = song.requesterName;
    const hash = document.createElement("small");
    hash.textContent = song.studentHash;
    student.append(name, hash);
    const votes = cell(String(song.votes));
    const status = document.createElement("td");
    status.append(statusElement(song));
    const actions = document.createElement("td");
    const actionGroup = document.createElement("div");
    actionGroup.className = "table-actions";

    const review = (statusValue, button) => {
        button.disabled = true;
        (async () => {
            try {
                await api(`/api/admin/songs/${song.id}/review`, { method: "PATCH", body: JSON.stringify({ status: statusValue }) });
                toast(statusValue === "APPROVED" ? "Approved and added to Up Next / 已通过并加入待播清单" : "Request rejected / 已拒绝该点歌");
                await Promise.all([loadSongs(), loadSummary()]);
            } catch (error) { handleError(error); } finally { button.disabled = false; }
        })();
    };
    if (!song.played && song.reviewStatus !== "APPROVED") {
        actionGroup.append(actionButton("Approve / 通过", "approve", (button) => review("APPROVED", button)));
    }
    if (!song.played && song.reviewStatus !== "REJECTED") {
        actionGroup.append(actionButton("Reject / 拒绝", "danger", (button) => review("REJECTED", button)));
    }
    if (song.reviewStatus === "APPROVED") {
        actionGroup.append(actionButton(song.played ? "Return / 恢复待播" : "Mark played / 标记已播", "", async (button) => {
            button.disabled = true;
            try {
                await api(`/api/admin/songs/${song.id}/played`, { method: "PATCH", body: JSON.stringify({ played: !song.played }) });
                toast(song.played ? "Returned to Up Next / 已恢复为待播放" : "Marked as played / 已标记为已播放");
                await Promise.all([loadSongs(), loadSummary()]);
            } catch (error) { handleError(error); } finally { button.disabled = false; }
        }));
    }
    actionGroup.append(actionButton("Delete / 删除", "danger", async (button) => {
        if (!window.confirm(`Delete “${song.songName}”? This lets the student submit again.\n确定删除这首点歌吗？删除后该学生可以重新点歌。`)) return;
        button.disabled = true;
        try {
            await api(`/api/admin/songs/${song.id}`, { method: "DELETE" });
            toast("Request deleted / 点歌记录已删除");
            await Promise.all([loadSongs(), loadSummary()]);
        } catch (error) { handleError(error); } finally { button.disabled = false; }
    }));
    actions.append(actionGroup);
    row.append(songCell, student, cell(song.message || "—", "message-cell"), votes, status,
        cell(formatTime(song.createdAt)), actions);
    return row;
}

async function loadSongs() {
    try {
        const filter = $("#admin-filter").value;
        const query = encodeURIComponent($("#admin-search").value.trim());
        const songs = await api(`/api/admin/songs?filter=${filter}&query=${query}`);
        const tbody = $("#admin-song-list");
        tbody.replaceChildren();
        if (!songs.length) {
            const row = document.createElement("tr");
            const empty = cell("No matching requests / 没有找到符合条件的点歌记录");
            empty.colSpan = 8;
            empty.className = "table-empty";
            row.append(empty);
            tbody.append(row);
            return;
        }
        songs.forEach((song) => tbody.append(songRow(song)));
    } catch (error) { handleError(error); }
}

async function loadStudents() {
    try {
        adminState.students = await api("/api/admin/students");
        renderStudents();
    } catch (error) { handleError(error); }
}

function renderStudents() {
    const query = $("#student-search").value.trim().toLocaleLowerCase();
    const filtered = adminState.students.filter((student) => student.name.toLocaleLowerCase().includes(query));
    const tbody = $("#admin-student-list");
    tbody.replaceChildren();
    if (!filtered.length) {
        const row = document.createElement("tr");
        const empty = cell("No matching students / 没有匹配的学生");
        empty.colSpan = 6;
        empty.className = "table-empty";
        row.append(empty);
        tbody.append(row);
        return;
    }
    filtered.forEach((student) => {
        const name = student.name;
        const row = document.createElement("tr");
        row.dataset.studentName = name;
        const nameCell = document.createElement("td");
        const strong = document.createElement("strong");
        strong.textContent = name;
        nameCell.append(strong);
        const access = studentAccessCell(
            student.forumModerator ? "Student moderator" : "Student",
            student.forumModerator ? "学生审核员" : "普通学生",
            student.forumModerator
        );
        const songAccess = studentAccessCell(
            student.songModerator ? "Song reviewer" : "Student",
            student.songModerator ? "点歌审核员" : "普通学生",
            student.songModerator
        );
        const videoAccess = studentAccessCell(
            student.videoUploader ? "Allowed" : "Not allowed",
            student.videoUploader ? "已授权" : "未授权",
            student.videoUploader
        );
        const actions = document.createElement("td");
        const actionGroup = document.createElement("div");
        actionGroup.className = "table-actions student-actions";
        actionGroup.append(actionButton(
            student.forumModerator ? "Revoke moderator" : "Make moderator",
            student.forumModerator ? "danger" : "approve",
            async (button) => {
                button.disabled = true;
                try {
                    await api("/api/admin/students/moderator", {
                        method: "PATCH",
                        body: JSON.stringify({ name, enabled: !student.forumModerator })
                    });
                    toast(student.forumModerator ? "Moderator permission revoked / 已收回审核员权限" : "Student moderator added / 已授予学生审核员权限");
                    await loadStudents();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            }, student.forumModerator ? "收回审核权限" : "授予审核权限"));
        actionGroup.append(actionButton(
            student.songModerator ? "Revoke song review" : "Allow song review",
            student.songModerator ? "danger" : "approve",
            async (button) => {
                button.disabled = true;
                try {
                    await api("/api/admin/students/song-moderator", {
                        method: "PATCH",
                        body: JSON.stringify({ name, enabled: !student.songModerator })
                    });
                    toast(student.songModerator ? "Song review permission revoked / 已收回点歌审核权限" : "Song reviewer added / 已授予点歌审核员权限");
                    await loadStudents();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            }, student.songModerator ? "收回点歌审核" : "授予点歌审核"));
        actionGroup.append(actionButton(
            student.videoUploader ? "Revoke video" : "Allow video",
            student.videoUploader ? "danger" : "approve",
            async (button) => {
                button.disabled = true;
                try {
                    await api("/api/admin/students/video-uploader", {
                        method: "PATCH",
                        body: JSON.stringify({ name, enabled: !student.videoUploader })
                    });
                    toast(student.videoUploader ? "Video permission revoked / 已收回视频发布权限" : "Video upload allowed / 已授权发布视频");
                    await loadStudents();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            }, student.videoUploader ? "收回视频权限" : "授权发布视频"));
        actionGroup.append(actionButton(
            student.volunteer ? "Revoke volunteer" : "Allow volunteer",
            student.volunteer ? "danger" : "approve",
            async (button) => {
                button.disabled = true;
                try {
                    await api("/api/admin/students/volunteer", {
                        method: "PATCH",
                        body: JSON.stringify({ name, enabled: !student.volunteer })
                    });
                    toast(student.volunteer ? "Volunteer permission revoked / 已收回志愿权限" : "Volunteer permission granted / 已授予志愿权限");
                    await loadStudents();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            }, student.volunteer ? "收回志愿权限" : "授权志愿权限"));
        actionGroup.append(actionButton("Remove", "danger", async (button) => {
            if (!window.confirm(`Remove ${name} from the roster? They will no longer be able to sign in.\n确定从名单中删除 ${name} 吗？删除后该学生将无法登录。`)) return;
            button.disabled = true;
            try {
                await api("/api/admin/students", { method: "DELETE", body: JSON.stringify({ name }) });
                toast("Student removed / 学生已删除");
                await Promise.all([loadStudents(), loadSummary()]);
            } catch (error) { handleError(error); } finally { button.disabled = false; }
        }, "删除"));
        actions.append(actionGroup);
        row.append(nameCell, access, songAccess, videoAccess, actions);
        tbody.append(row);
    });
}

function updateTeacherSelection() {
    const boxes = [...document.querySelectorAll(".teacher-checkbox")];
    const selected = boxes.filter((box) => box.checked);
    const all = boxes.length > 0 && selected.length === boxes.length;
    $("#teacher-select-all").checked = all;
    $("#teacher-select-all").indeterminate = selected.length > 0 && !all;
    $("#teacher-delete-selected").disabled = selected.length === 0;
}

$("#teacher-select-all").addEventListener("change", (event) => {
    document.querySelectorAll(".teacher-checkbox").forEach((box) => { box.checked = event.target.checked; });
    updateTeacherSelection();
});

$("#teacher-delete-selected").addEventListener("click", async () => {
    const names = [...document.querySelectorAll(".teacher-checkbox")].filter((box) => box.checked).map((box) => box.value);
    if (!names.length) return;
    if (!window.confirm(`Delete ${names.length} selected teachers? / 确定删除选中的 ${names.length} 位教师吗？`)) return;
    const button = $("#teacher-delete-selected");
    button.disabled = true;
    try {
        const result = await api("/api/admin/teachers/batch", {
            method: "POST",
            body: JSON.stringify({ action: "DELETE", names })
        });
        toast(`Deleted ${result.deleted} teachers / 已删除 ${result.deleted} 位教师`);
        await loadTeacherList();
    } catch (error) { handleError(error); } finally { updateTeacherSelection(); }
});

$("#teacher-add-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    try {
        await api("/api/admin/teachers", {
            method: "POST",
            body: JSON.stringify({ name: $("#teacher-name").value.trim() })
        });
        toast("Teacher added / 教师已添加");
        form.reset();
        await loadTeacherList();
    } catch (error) { handleError(error); } finally { button.disabled = false; }
});

$("#teacher-password-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    const message = $("#teacher-password-message");
    button.disabled = true;
    message.textContent = "";
    try {
        await api("/api/admin/teacher-password", {
            method: "PATCH",
            body: JSON.stringify({
                newPassword: $("#teacher-new-password").value,
                confirmPassword: $("#teacher-confirm-password").value
            })
        });
        message.textContent = "Teacher password updated. It is effective immediately. / 教师统一密码已修改并立即生效";
        form.reset();
        toast("Teacher password updated / 教师统一密码已修改");
    } catch (error) {
        message.textContent = error.message;
        handleError(error);
    } finally { button.disabled = false; }
});

async function loadTeacherList() {
    try {
        const teachers = await api("/api/admin/teachers");
        const list = $("#teacher-list");
        list.replaceChildren();
        if (!teachers.length) {
            const empty = document.createElement("p");
            empty.className = "muted";
            empty.textContent = "No teachers imported yet. / 尚未导入教师";
            list.append(empty);
            updateTeacherSelection();
            return;
        }
        teachers.forEach((name) => {
            const row = document.createElement("div");
            row.className = "teacher-list-row";
            const checkbox = document.createElement("input");
            checkbox.type = "checkbox";
            checkbox.className = "teacher-checkbox";
            checkbox.value = name;
            checkbox.setAttribute("aria-label", `Select ${name} / 选择 ${name}`);
            checkbox.addEventListener("change", updateTeacherSelection);
            const label = document.createElement("strong");
            label.textContent = name;
            const remove = document.createElement("button");
            remove.type = "button";
            remove.className = "table-button danger";
            remove.textContent = "Remove / 删除";
            remove.addEventListener("click", async () => {
                if (!window.confirm(`Remove ${name} from teachers? / 确定删除教师“${name}”吗？`)) return;
                remove.disabled = true;
                try {
                    await api(`/api/admin/teachers/${encodeURIComponent(name)}`, { method: "DELETE" });
                    toast("Teacher removed / 教师已删除");
                    await loadTeacherList();
                } catch (error) { handleError(error); } finally { remove.disabled = false; }
            });
            row.append(checkbox, label, remove);
            list.append(row);
        });
        updateTeacherSelection();
    } catch (error) { handleError(error); }
}

$("#teacher-import-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    const file = $("#teacher-file").files[0];
    const result = $("#teacher-import-result");
    if (!file) {
        result.textContent = "Choose a TXT file first. / 请先选择 TXT 文件";
        return;
    }
    button.disabled = true;
    result.textContent = "Importing teachers… / 正在导入教师……";
    try {
        const body = new FormData();
        body.append("file", file);
        const imported = await api("/api/admin/teachers/import", { method: "POST", body });
        result.textContent = `Added ${imported.addedCount}; skipped ${imported.duplicateCount} duplicates / 已新增 ${imported.addedCount} 位教师，跳过 ${imported.duplicateCount} 个重复姓名`;
        form.reset();
        await loadTeacherList();
    } catch (error) {
        result.textContent = error.message;
        handleError(error);
    } finally {
        button.disabled = false;
    }
});

const SLOGAN_FIELDS = [
    "forumTitle", "forumSubtitle", "melodyTitle", "melodySubtitle",
    "volunteerTitle", "volunteerSubtitle", "gpaTitle", "gpaSubtitle"
];

function populateSloganInputs(settings) {
    SLOGAN_FIELDS.forEach(field => {
        const id = `#setting-${field.replace(/[A-Z]/g, letter => `-${letter.toLowerCase()}`)}`;
        $(id).value = settings[field] || "";
    });
}

async function loadSettings() {
    try {
        const settings = await api("/api/admin/settings");
        // 所有管理员界面跟随当前网站皮肤，所有白名单管理员均可修改。
        window.CampusSkin?.apply(settings.siteSkin || "LIGHT");
        $("#setting-site-name").value = settings.siteName;
        $("#setting-site-description").value = settings.siteDescription;
        document.title = `Station Console · ${settings.siteName}`;
        $(".brand small").textContent = `${settings.siteName} · 广播站后台`;
        $("#setting-announcement").value = settings.announcement;
        $("#setting-rules").value = settings.rules;
        $("#setting-volunteer-graduation-hours").value = settings.volunteerGraduationHours ?? 40;
        $("#setting-site-skin").value = settings.siteSkin || "LIGHT";
        syncSkinChoices();
        populateSloganInputs(settings);
        $("#setting-registration-open").checked = settings.registrationOpen;
        $("#setting-requests-open").checked = settings.requestsOpen;
        $("#setting-votes-open").checked = settings.votesOpen;
        $("#setting-forum-open").checked = settings.forumOpen !== false;
        $("#setting-melody-open").checked = settings.melodyOpen !== false;
        $("#setting-volunteer-open").checked = settings.volunteerOpen !== false;
        $("#setting-cafeteria-open").checked = settings.cafeteriaOpen !== false;
        $("#setting-gpa-open").checked = settings.gpaOpen !== false;
    } catch (error) { handleError(error); }
}

async function loadLogs() {
    try {
        const logs = await api("/api/admin/logs");
        const list = $("#admin-log-list");
        list.replaceChildren();
        if (!logs.length) {
            const empty = document.createElement("div");
            empty.className = "empty-state";
            empty.textContent = "No activity yet / 暂无操作日志";
            list.append(empty);
            return;
        }
        logs.forEach((log) => {
            const item = document.createElement("div");
            item.className = "log-item";
            const time = document.createElement("time");
            time.textContent = formatTime(log.createdAt);
            const actor = document.createElement("strong");
            actor.textContent = log.actor;
            const action = document.createElement("span");
            action.textContent = log.action;
            const target = document.createElement("span");
            target.textContent = log.target || "—";
            item.append(time, actor, action, target);
            list.append(item);
        });
    } catch (error) { handleError(error); }
}

function addUpdateItemEditor(technical = false) {
    const container = $(technical ? "#technical-update-items-editor" : "#update-items-editor");
    const editor = document.createElement("div");
    editor.className = "update-item-editor";
    const fields = technical ? `
        <label>中文标题<input class="update-title-zh" maxlength="120" required></label>
        <label>中文说明<textarea class="update-description-zh" rows="3" maxlength="2000" required></textarea></label>` : `
        <div class="form-two-columns"><div><label>English title</label><input class="update-title-en" maxlength="120" required></div><div><label>中文标题</label><input class="update-title-zh" maxlength="120" required></div></div>
        <div class="form-two-columns"><div><label>English description</label><textarea class="update-description-en" rows="3" maxlength="2000" required></textarea></div><div><label>中文说明</label><textarea class="update-description-zh" rows="3" maxlength="2000" required></textarea></div></div>`;
    // 技术日志只编辑中文，用户日志继续编辑中英双语。
    editor.innerHTML = `${fields}<button class="table-button danger remove-update-item" type="button">Remove / 删除此条</button>`;
    editor.querySelector(".remove-update-item").addEventListener("click", () => {
        const all = container.querySelectorAll(".update-item-editor");
        if (all.length === 1) {
            toast(technical ? "Keep at least one technical entry / 至少保留一条技术日志" : "Keep at least one user note / 至少保留一条用户说明", true);
            return;
        }
        editor.remove();
    });
    container.append(editor);
}

function collectUpdateItems(technical = false) {
    const container = $(technical ? "#technical-update-items-editor" : "#update-items-editor");
    return [...container.querySelectorAll(".update-item-editor")].map((editor) => ({
        titleEn: technical ? null : editor.querySelector(".update-title-en").value.trim(),
        descriptionEn: technical ? null : editor.querySelector(".update-description-en").value.trim(),
        titleZh: editor.querySelector(".update-title-zh").value.trim(),
        descriptionZh: editor.querySelector(".update-description-zh").value.trim()
    }));
}

function appendUpdateItems(article, items, technical = false) {
    const section = document.createElement("section");
    section.className = `admin-update-section${technical ? " technical" : ""}`;
    const heading = document.createElement("h3");
    heading.textContent = technical ? "Technical release log / 专业技术日志" : "User-facing notes / 用户更新说明";
    section.append(heading);
    if (!Array.isArray(items) || !items.length) {
        const empty = document.createElement("p");
        empty.className = "muted";
        empty.textContent = "No separate technical entry was recorded for this legacy version. / 此历史版本未单独记录技术日志。";
        section.append(empty);
    } else {
        items.forEach((item) => {
            const row = document.createElement("div");
            row.className = "admin-update-item";
            const chinese = document.createElement(technical ? "p" : "small");
            chinese.textContent = `${item.titleZh}：${item.descriptionZh}`;
            if (technical) row.append(chinese);
            else {
                const english = document.createElement("p");
                english.textContent = `${item.titleEn}: ${item.descriptionEn}`;
                row.append(english, chinese);
            }
            section.append(row);
        });
    }
    article.append(section);
}

async function loadUpdates() {
    try {
        const releases = await api("/api/admin/updates");
        const list = $("#admin-update-list");
        list.replaceChildren();
        releases.forEach((release, releaseIndex) => {
            const article = document.createElement("article");
            article.className = "card admin-update-release";
            const heading = document.createElement("div");
            heading.className = "admin-update-heading";
            const title = document.createElement("strong");
            title.textContent = `${releaseIndex === 0 ? "Latest · " : ""}Version ${release.version}`;
            const date = document.createElement("time");
            date.dateTime = release.releaseDate;
            date.textContent = release.releaseDate;
            heading.append(title, date);
            article.append(heading);
            appendUpdateItems(article, release.items);
            appendUpdateItems(article, release.technicalItems, true);
            list.append(article);
        });
    } catch (error) { handleError(error); }
}

$("#refresh-updates").addEventListener("click", loadUpdates);
$("#add-update-item").addEventListener("click", () => addUpdateItemEditor());
$("#add-technical-update-item").addEventListener("click", () => addUpdateItemEditor(true));
$("#update-release-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    $("#update-release-message").textContent = "";
    try {
        const release = await api("/api/admin/updates", {
            method: "POST",
            body: JSON.stringify({
                version: $("#update-release-version").value.trim(),
                releaseDate: $("#update-release-date").value,
                items: collectUpdateItems(),
                technicalItems: collectUpdateItems(true)
            })
        });
        form.reset();
        $("#update-items-editor").replaceChildren();
        $("#technical-update-items-editor").replaceChildren();
        addUpdateItemEditor();
        addUpdateItemEditor(true);
        $("#update-release-date").value = new Date().toISOString().slice(0, 10);
        $("#update-release-message").textContent = `Version ${release.version} published with separate user and technical notes / 版本 ${release.version} 的用户说明与技术日志已分别发布`;
        await loadUpdates();
        toast("Release published / 更新记录已发布");
    } catch (error) {
        $("#update-release-message").textContent = error.message;
        handleError(error);
    } finally { button.disabled = false; }
});

$("#admin-login-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button[type=submit]");
    button.disabled = true;
    $("#admin-login-error").textContent = "";
    try {
        const session = await api("/api/auth/admin/login", {
            method: "POST",
            body: JSON.stringify({ username: $("#admin-username").value.trim(), password: $("#admin-password").value })
        });
        adminState.csrf = session.csrfToken;
        $("#admin-login-form").reset();
        await showAdminApp(session);
    } catch (error) {
        $("#admin-login-error").textContent = error.message;
    } finally { button.disabled = false; }
});

$("#admin-logout").addEventListener("click", async () => {
    try {
        await api("/api/auth/admin/logout", { method: "POST" });
        adminState.csrf = "";
        showAdminLogin();
    } catch (error) { handleError(error); }
});

$("#admin-student-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const input = $("#admin-student-name");
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    try {
        await api("/api/admin/students", { method: "POST", body: JSON.stringify({ name: input.value.trim() }) });
        form.reset();
        input.focus();
        toast("Student added / 学生已添加");
        await Promise.all([loadStudents(), loadSummary()]);
    } catch (error) { handleError(error); } finally { button.disabled = false; }
});
$("#admin-student-file").addEventListener("change", () => {
    $("#student-upload-result").textContent = "";
});

$("#admin-student-upload-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const input = $("#admin-student-file");
    const button = form.querySelector("button[type=submit]");
    const resultElement = $("#student-upload-result");
    const file = input.files[0];
    if (!file) return;
    button.disabled = true;
    resultElement.textContent = "";
    try {
        const body = new FormData();
        body.append("file", file);
        const result = await api("/api/admin/students/batch", { method: "POST", body });
        let message = `Added ${result.addedCount}; skipped ${result.duplicateCount} duplicates / 已新增 ${result.addedCount} 人，跳过 ${result.duplicateCount} 个重复姓名`;
        if (result.duplicateNames.length) {
            const preview = result.duplicateNames.slice(0, 6).join(", ");
            const remaining = result.duplicateNames.length > 6 ? ` +${result.duplicateNames.length - 6} more` : "";
            message += `. Skipped: ${preview}${remaining}`;
        }
        resultElement.textContent = message;
        form.reset();
        toast("TXT import complete / TXT 批量添加完成");
        await Promise.all([loadStudents(), loadSummary()]);
    } catch (error) { handleError(error); } finally { button.disabled = false; }
});

$("#student-search").addEventListener("input", renderStudents);
$("#refresh-logs").addEventListener("click", loadLogs);

$$('[data-admin-panel]').forEach((tab) => tab.addEventListener("click", () => {
    adminState.panel = tab.dataset.adminPanel;
    $$('[data-admin-panel]').forEach((item) => {
        item.classList.toggle("active", item === tab);
        item.setAttribute("aria-selected", String(item === tab));
    });
    $$(".admin-panel").forEach((panel) => panel.classList.toggle("hidden", panel.id !== `admin-panel-${adminState.panel}`));
    CampusMotion.segmented($(".admin-tabs"), tab);
    CampusMotion.view($(`#admin-panel-${adminState.panel}`));
    if (adminState.panel === "logs") loadLogs();
    if (adminState.panel === "updates") loadUpdates();
    if (adminState.panel === "settings") loadSettings();
    if (adminState.panel === "cafeteria") window.loadCafeteriaAdmin?.();
    if (adminState.panel === "students") {
        loadStudents();
        loadTeacherList();
    }
}));

$("#settings-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button[type=submit]");
    button.disabled = true;
    $("#settings-message").textContent = "";
    try {
        const settings = await api("/api/admin/settings", {
            method: "PATCH",
            body: JSON.stringify({
                siteName: $("#setting-site-name").value.trim(),
                siteDescription: $("#setting-site-description").value.trim(),
                announcement: $("#setting-announcement").value.trim(),
                rules: $("#setting-rules").value.trim(),
                registrationOpen: $("#setting-registration-open").checked,
                requestsOpen: $("#setting-requests-open").checked,
                votesOpen: $("#setting-votes-open").checked,
                forumOpen: $("#setting-forum-open").checked,
                melodyOpen: $("#setting-melody-open").checked,
                volunteerOpen: $("#setting-volunteer-open").checked,
                cafeteriaOpen: $("#setting-cafeteria-open").checked,
                gpaOpen: $("#setting-gpa-open").checked,
                volunteerGraduationHours: Number($("#setting-volunteer-graduation-hours").value),
                siteSkin: $("#setting-site-skin").value,
                ...Object.fromEntries(SLOGAN_FIELDS.map(field => {
                    const id = `#setting-${field.replace(/[A-Z]/g, letter => `-${letter.toLowerCase()}`)}`;
                    return [field, $(id).value.trim()];
                }))
            })
        });
        window.CampusSkin?.apply(settings.siteSkin || "LIGHT");
        document.title = `Station Console · ${settings.siteName}`;
        $(".brand small").textContent = `${settings.siteName} · 广播站后台`;
        $("#settings-message").textContent = "Saved. Changes are live on the student site. / 设置已保存，并立即在学生端生效。";
        toast("Settings saved / 系统设置已保存");
    } catch (error) { handleError(error); } finally { button.disabled = false; }
});

addUpdateItemEditor();
addUpdateItemEditor(true);
$("#update-release-date").value = new Date().toISOString().slice(0, 10);

function syncSkinChoices() {
    const selected = $("#setting-site-skin").value;
    document.querySelectorAll("[data-skin-choice]").forEach(button => {
        button.setAttribute("aria-pressed", button.dataset.skinChoice === selected ? "true" : "false");
    });
}

$("#setting-site-skin").addEventListener("change", syncSkinChoices);
document.querySelectorAll("[data-skin-choice]").forEach(button => {
    button.addEventListener("click", () => {
        const select = $("#setting-site-skin");
        if (select.value === button.dataset.skinChoice) return;
        select.value = button.dataset.skinChoice;
        select.dispatchEvent(new Event("change", { bubbles: true }));
    });
});
syncSkinChoices();

(async function initialize() {
    try {
        // 登录页同样需要当前皮肤；公开配置不包含任何管理员私有信息。
        const [session, publicSettings] = await Promise.all([
            api("/api/auth/admin/session"),
            api("/api/settings/public").catch(() => ({ siteSkin: "LIGHT" }))
        ]);
        window.CampusSkin?.apply(publicSettings.siteSkin || "LIGHT");
        adminState.csrf = session.csrfToken;
        if (session.role === "admin") await showAdminApp(session);
        else showAdminLogin();
    } catch (error) {
        showAdminLogin("Unable to connect. Please refresh and try again. / 暂时无法连接服务器，请稍后刷新");
    }
})();
