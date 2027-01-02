"use strict";

const state = { csrf: "", user: null, settings: null, activePanel: "request", activeService: "home", forumLoaded: false, latestUpdate: null, postImage: null, postVideo: null, avatarImage: null, selectedTrack: null, currentTrack: null, currentPlaybackExpiresAt: 0, currentLyrics: [], currentLyricIndex: -1, neteaseAccount: { connected: false, nickname: "" } };
const UPDATE_STORAGE_KEY = "campus-services:seen-updates";
const COOKIE_CONSENT_STORAGE_KEY = "campus-services:cookie-consent";
let sessionMonitor = null;
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

async function api(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = { "Accept": "application/json", ...(options.headers || {}) };
    if (options.body && !(options.body instanceof FormData)) headers["Content-Type"] = "application/json";
    if (method !== "GET" && state.csrf) headers["X-CSRF-Token"] = state.csrf;
    const response = await fetch(path, { ...options, method, headers, credentials: "same-origin" });
    const body = await response.json().catch(() => ({ success: false, message: "Unrecognized server response / 服务器返回了无法识别的内容" }));
    if (!response.ok || !body.success) {
        const error = new Error(body.message || "Request failed. Please try again. / 请求失败，请稍后重试");
        error.status = response.status;
        throw error;
    }
    return body.data;
}

function uploadWithProgress(path, options = {}) {
    return new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        xhr.open(options.method || "POST", path);
        xhr.withCredentials = true;
        xhr.setRequestHeader("Accept", "application/json");
        Object.entries(options.headers || {}).forEach(([name, value]) => xhr.setRequestHeader(name, value));
        if (state.csrf) xhr.setRequestHeader("X-CSRF-Token", state.csrf);
        xhr.upload.addEventListener("progress", (event) => {
            if (event.lengthComputable) options.onProgress?.(event.loaded, event.total);
        });
        xhr.upload.addEventListener("load", () => options.onUploadComplete?.());
        xhr.addEventListener("load", () => {
            let body;
            try {
                body = JSON.parse(xhr.responseText);
            } catch {
                body = { success: false, message: "Unrecognized server response / 服务器返回了无法识别的内容" };
            }
            if (xhr.status < 200 || xhr.status >= 300 || !body.success) {
                const error = new Error(body.message || "Request failed. Please try again. / 请求失败，请稍后重试");
                error.status = xhr.status;
                reject(error);
                return;
            }
            resolve(body.data);
        });
        xhr.addEventListener("error", () => {
            const error = new Error("Network interrupted. Please try again. / 网络连接中断，请重试");
            error.status = 0;
            reject(error);
        });
        xhr.send(options.body);
    });
}

function toast(message, isError = false) {
    const element = $("#toast");
    element.textContent = message;
    element.classList.toggle("error", isError);
    element.classList.add("show");
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => element.classList.remove("show"), 3600);
}

function moveAuthIndicator(tab, animate = true) {
    window.CampusMotion?.segmented($(".auth-switch"), tab, animate);
}

function switchAuthPanel(panel) {
    const selected = ["login", "register", "teacher"].includes(panel) ? panel : "login";
    $("#auth-dialog").scrollTop = 0;
    $(".auth-switch").dataset.active = selected;
    const tabs = { login: "#login-tab", register: "#register-tab", teacher: "#teacher-tab" };
    moveAuthIndicator($(tabs[selected]));
    const inputs = { login: "#student-name", register: "#register-name", teacher: "#teacher-name" };
    for (const name of Object.keys(tabs)) {
        const active = name === selected;
        $(`#${name}-panel`).classList.toggle("hidden", !active);
        $(tabs[name]).classList.toggle("active", active);
        $(tabs[name]).setAttribute("aria-selected", String(active));
    }
    CampusMotion.view($(`#${selected}-panel`));
    $("#login-error").textContent = "";
    $("#register-error").textContent = "";
    $("#teacher-login-error").textContent = "";
    updateRegistrationState();
    prepareTurnstile(selected);
    if (selected !== "register" || state.settings?.registrationOpen !== false) {
        requestAnimationFrame(() => $(inputs[selected]).focus({ preventScroll: true }));
    }
}

function updateRegistrationState() {
    const open = state.settings?.registrationOpen !== false;
    $("#register-form").classList.toggle("hidden", !open);
    $("#registration-closed").classList.toggle("hidden", open);
    $("#register-form button[type=submit]").disabled = !open;
    if (!open) $("#register-error").textContent = "";
}

function updateModeratorAccess() {
    const active = Boolean(state.user?.forumModerator);
    $("#forum-moderation-link").classList.toggle("hidden", !active);
    if (!active && $("#moderation-dialog").open) $("#moderation-dialog").close();
    // 点歌审核使用独立权限，不继承论坛审核员身份。
    window.updateSongModeratorAccess?.();
}

async function prepareTurnstile(panel) {
    if (!state.settings?.turnstileEnabled) return;
    // 隐藏弹窗中的 flexible 小组件可能初始化失败，只在对应面板可见时渲染。
    const dialog = $("#auth-dialog");
    const panelElement = $(`#${panel}-panel`);
    if (!dialog?.open || panelElement?.classList.contains("hidden")) return;
    const action = { login: "student-login", register: "student-register", teacher: "teacher-login" }[panel];
    const errorElement = $({ login: "#login-error", register: "#register-error", teacher: "#teacher-login-error" }[panel]);
    try {
        await CampusTurnstile.render(
            `${panel}-turnstile`,
            action,
            () => { errorElement.textContent = ""; },
            (message) => { errorElement.textContent = message; }
        );
    } catch {
        // 提交时会显示统一的验证错误，用户可刷新后重试。
    }
}

async function requireTurnstile(panel) {
    if (!state.settings?.turnstileEnabled) return "";
    await prepareTurnstile(panel);
    const token = CampusTurnstile.response(`${panel}-turnstile`);
    if (!token) throw new Error("Please complete human verification. / 请先完成人机验证");
    return token;
}

function resetTurnstile(panel) {
    if (state.settings?.turnstileEnabled) CampusTurnstile.reset(`${panel}-turnstile`);
}

function applyAvatar(element, url, name) {
    if (!element) return;
    const initial = [...(name || "S")][0] || "S";
    element.textContent = url ? "" : initial;
    element.classList.toggle("has-image", Boolean(url));
    element.style.backgroundImage = url ? `url("${String(url).replace(/["\\]/g, "")}")` : "";
}

function avatarElement(url, name) {
    const avatar = document.createElement("span");
    avatar.className = "avatar";
    applyAvatar(avatar, url, name);
    return avatar;
}

function updateAuthUI() {
    CampusPassword.sync(state.user);
    const signedIn = Boolean(state.user);
    $("#header-login-button").classList.toggle("hidden", signedIn);
    $("#header-profile-button").classList.toggle("hidden", !signedIn);
    $("#guest-post-prompt").classList.toggle("hidden", signedIn);
    $("#open-post-dialog").classList.toggle("hidden", !signedIn);
    if (!signedIn) {
        $("#post-dialog").close();
        $("#post-form").reset();
        $("#post-length").textContent = "0";
        $("#post-error").textContent = "";
        clearPostImage();
        clearPostVideo();
    }
    $("#guest-song-prompt").classList.toggle("hidden", signedIn);
    if (signedIn) {
        const name = state.user.name;
        $("#header-user").textContent = name;
        [$("#header-avatar"), $("#post-avatar"), $("#avatar-dialog-preview")]
            .forEach((element) => applyAvatar(element, state.user.avatarUrl, name));
    } else {
        $("#header-user").textContent = "";
        closeAccountMenu();
    }
    updateModeratorAccess();
    updateRequestState();
    updateVolunteerAccess();
    window.CampusCafeteria?.updateAccess();
    window.CampusHome?.updateAccess();
}

function openAuthDialog(message = "") {
    // 先让弹窗进入可见状态，再初始化当前登录面板的人机验证。
    if (!$("#auth-dialog").open) $("#auth-dialog").showModal();
    switchAuthPanel("login");
    $("#login-error").textContent = message;
}

let initialView = new URLSearchParams(window.location.search).get("view");

async function showGuest() {
    clearInterval(sessionMonitor);
    sessionMonitor = null;
    state.user = null;
    state.forumLoaded = false;
    stopNeteasePlayback();
    resetNeteaseAccountState();
    clearSelectedNeteaseTrack();
    if ($("#auth-dialog").open) $("#auth-dialog").close();
    $("#app-view").classList.remove("hidden");
    $$(".service-nav-button").forEach((button) => button.classList.remove("hidden"));
    updateAuthUI();
    window.CampusGpa?.setSession({ role: "guest", csrfToken: "" });
    await Promise.all([loadSettings(), loadForum()]);
    const requestedView = initialView;
    initialView = null;
    switchService(["home", "forum", "melody", "volunteer", "cafeteria", "gpa"].includes(requestedView) ? requestedView : state.activeService || "home");
}

function showLogin(message = "") {
    showGuest().catch((error) => toast(error.message, true)).finally(() => openAuthDialog(message));
}

async function showApp(session) {
    state.user = session;
    if ($("#auth-dialog").open) $("#auth-dialog").close();
    $("#app-view").classList.remove("hidden");
    $$(".service-nav-button").forEach((button) => button.classList.remove("hidden"));
    updateAuthUI();
    window.CampusGpa?.setSession(session);
    await Promise.all([loadSettings(), loadForum(), loadNeteaseAccount()]);
    const requestedView = initialView;
    initialView = null;
    switchService(["home", "forum", "melody", "volunteer", "cafeteria", "gpa"].includes(requestedView) ? requestedView : state.activeService || "home");
    startSessionMonitor();
}

const SERVICE_SLOGAN_DEFAULTS = {
    forum: { title: "Share ideas, build community!", subtitle: "分享想法，共建社区！" },
    melody: { title: "Your song, your story！", subtitle: "你的歌，你的故事！" },
    volunteer: { title: "Serve. Share. Grow.", subtitle: "用志愿服务连接校园。" },
    cafeteria: { title: "Today's menu, shared by students.", subtitle: "食堂每日菜品，同学实拍与真实评价。" },
    gpa: { title: "Every mark. Every weight.", subtitle: "每一项成绩，都有它自己的分量。" }
};

const SERVICE_HEADINGS = {
    forum: ["Forum", "校园论坛"],
    melody: ["Melody", "校园点歌台"],
    volunteer: ["Volunteer", "志愿服务"],
    cafeteria: ["Cafeteria", "食堂每日菜品"]
};

function applyServiceSlogans(settings = state.settings) {
    if (state.activeService === "home") return;
    const active = SERVICE_SLOGAN_DEFAULTS[state.activeService] ? state.activeService : "forum";
    const defaults = SERVICE_SLOGAN_DEFAULTS[active];
    const title = settings?.[`${active}Title`]?.trim() || defaults.title;
    const subtitle = settings?.[`${active}Subtitle`]?.trim() || defaults.subtitle;
    if (active === "gpa") {
        if (window.CampusGpa?.applySlogans) window.CampusGpa.applySlogans({ gpaTitle: title, gpaSubtitle: subtitle });
        else {
            $("#gpa-title").textContent = title;
            $("#gpa-view .gpa-hero .hero-zh").textContent = subtitle;
        }
        return;
    }
    // Keep administrator-written headings, shortening only the built-in copy.
    const [en, zh] = SERVICE_HEADINGS[active];
    const customized = title !== defaults.title || subtitle !== defaults.subtitle;
    $("#service-eyebrow").hidden = !customized;
    $("#service-eyebrow").textContent = customized ? en + " · " + zh : "";
    $("#service-title").textContent = customized ? title : en;
    $("#service-description").textContent = customized ? subtitle : zh;
}

function switchService(service) {
    if (!isServiceOpen(service)) {
        toast(`${SERVICE_NAMES_ZH[service] || "该栏目"}已下架，恢复前暂不可用`, true);
        service = "home";
    }
    const services = ["forum", "melody", "volunteer", "cafeteria", "gpa", "home"];
    const active = services.includes(service) ? service : "home";
    const previous = state.activeService;
    const forum = active === "forum";
    const melody = active === "melody";
    const gpa = active === "gpa";
    const home = active === "home";
    const outgoing = services.includes(previous) ? $(`#${previous}-view`) : null;
    const incoming = $(`#${active}-view`);
    state.activeService = active;
    applyServiceVisibility();
    CampusMotion.slide(outgoing, incoming);
    if (previous !== active) window.scrollTo({ top: 0, behavior: "instant" });
    services.forEach((name) => {
        if (name !== previous && name !== active) $(`#${name}-view`).classList.add("hidden");
    });
    $(".welcome-row").classList.toggle("hidden", gpa || home);
    $("#rules-button").classList.toggle("hidden", !melody);
    $("#volunteer-guide-button").classList.toggle("hidden", active !== "volunteer");
    if (!melody && $("#rules-dialog").open) $("#rules-dialog").close();
    if (active !== "volunteer") {
        if ($("#volunteer-guide-dialog").open) $("#volunteer-guide-dialog").close();
        if ($("#volunteer-participants-dialog").open) $("#volunteer-participants-dialog").close();
    }
    [
        [$("#forum-nav"), "forum"],
        [$("#melody-nav"), "melody"],
        [$("#volunteer-nav"), "volunteer"],
        [$("#cafeteria-nav"), "cafeteria"],
        [$("#gpa-nav"), "gpa"],
        [$("#home-nav"), "home"]
    ].forEach(([button, name]) => {
        const selected = active === name;
        button.classList.toggle("active", selected);
        if (selected) button.setAttribute("aria-current", "page");
        else button.removeAttribute("aria-current");
    });
    CampusMotion.segmented($("#primary-navigation"), $(`#${active}-nav`));
    applyServiceSlogans();
    if (forum) {
        if (!state.forumLoaded) loadForum();
    } else if (melody) {
        CampusMotion.segmented($(".content-tabs"), $(".content-tabs .tab.active"), false);
        Promise.all([loadSettings(), loadSongs("pending"), loadSongs("played")]).catch(handleError);
    } else if (active === "volunteer") {
        Promise.all([loadSettings(), loadVolunteerTasks()]).catch(handleError);
    } else if (active === "cafeteria") {
        window.CampusCafeteria?.activate().catch(handleError);
    } else if (home) {
        window.CampusHome?.activate().catch(handleError);
    } else {
        window.CampusGpa?.initialize();
    }
}

function startSessionMonitor() {
    clearInterval(sessionMonitor);
    sessionMonitor = setInterval(async () => {
        const currentName = state.user?.name;
        const currentRole = state.user?.role;
        if (!currentName) return;
        try {
            const session = await api("/api/auth/session");
            // 后台登录会轮换 CSRF，同步给主站后续写操作，避免双身份共存时误报。
            state.csrf = session.csrfToken || state.csrf;
            if (session.role !== currentRole || session.name !== currentName) {
                state.csrf = "";
                showLogin("This account signed in on another device. You have been signed out. / 该账号已在其他设备登录，你已掉线");
            } else {
                const permissionChanged = Boolean(state.user?.forumModerator) !== Boolean(session.forumModerator);
                const songPermissionChanged = Boolean(state.user?.songModerator) !== Boolean(session.songModerator);
                const submissionChanged = state.user.hasSubmitted !== session.hasSubmitted
                    || state.user.submissionReviewStatus !== session.submissionReviewStatus
                    || Number(state.user.semesterSubmissionCount) !== Number(session.semesterSubmissionCount)
                    || Number(state.user.semesterRequestLimit) !== Number(session.semesterRequestLimit);
                state.user.hasSubmitted = Boolean(session.hasSubmitted);
                state.user.submissionReviewStatus = session.submissionReviewStatus || null;
                state.user.semesterSubmissionCount = Number(session.semesterSubmissionCount) || 0;
                state.user.semesterRequestLimit = Number(session.semesterRequestLimit) || 1;
                state.user.semesterKey = session.semesterKey || "";
                state.user.semesterLabel = session.semesterLabel || "";
                state.user.forumModerator = Boolean(session.forumModerator);
                state.user.songModerator = Boolean(session.songModerator);
                state.user.videoUploader = Boolean(session.videoUploader);
                if (state.user.hasPassword !== session.hasPassword) {
                    state.user.hasPassword = session.hasPassword;
                    CampusPassword.sync(state.user);
                }
                updateModeratorAccess();
                // 管理员审核后，在线用户无需重新登录即可看到通过提示。
                if (submissionChanged) updateRequestState();
                if (permissionChanged) await loadForum();
                if (songPermissionChanged && $("#song-moderation-dialog").open) await loadSongModerationQueue();
                await loadSettings();
                if (!isServiceOpen(state.activeService)) switchService("home");
            }
        } catch (error) {
            // 网络暂时不可用时保留当前页面，下次继续检查。
        }
    }, 10000);
}

function updateRequestState() {
    const submitted = Boolean(state.user?.hasSubmitted);
    const approved = state.user?.submissionReviewStatus === "APPROVED";
    const open = state.settings?.requestsOpen !== false;
    const count = Math.max(0, Number(state.user?.semesterSubmissionCount) || 0);
    const limit = Math.max(1, Number(state.settings?.semesterRequestLimit ?? state.user?.semesterRequestLimit) || 1);
    const limitReached = Boolean(state.user) && count >= limit;
    const reviewRequired = state.settings?.songReviewRequired !== false;
    $("#song-form").classList.toggle("hidden", !state.user || limitReached || !open);
    $("#submitted-state").classList.toggle("hidden", !submitted || !state.user);
    $("#submitted-pending-content").classList.toggle("hidden", approved);
    $("#submitted-approved-content").classList.toggle("hidden", !approved);
    const status = $("#request-status");
    status.textContent = open ? "Open / 开放中" : "Closed / 暂未开放";
    status.classList.toggle("closed", !open);
    const semester = state.settings?.semesterLabel || "本学期";
    const remaining = Math.max(0, limit - count);
    const reviewText = reviewRequired ? "审核通过后进入待播清单" : "免审核，提交后直接进入待播清单";
    $("#song-request-policy").textContent = state.user
        ? `${semester}已点 ${count}/${limit} 首，剩余 ${remaining} 首；${reviewText}。`
        : `每位学生每学期可点 ${limit} 首；${reviewText}。`;
    $("#submit-song").disabled = !open || limitReached || !state.selectedTrack;
    $("#song-name").disabled = !open || limitReached;
    $("#artist").disabled = !open || limitReached;
    $("#message").disabled = !open || limitReached;
    $("#netease-search-input").disabled = !open || limitReached;
    $("#netease-search-button").disabled = !open || limitReached;
}

function applySiteIdentity(settings) {
    const siteName = settings.siteName?.trim() || "校园服务";
    const siteDescription = settings.siteDescription?.trim() || "Campus services, all in one place. / 校园服务，一站可达。";
    $$('[data-site-name]').forEach((element) => element.textContent = siteName);
    $$('[data-site-description]').forEach((element) => element.textContent = siteDescription);
    document.title = `${siteName} · Campus Services`;
    $(".brand").setAttribute("aria-label", `${siteName}首页 / Campus Services home`);
    $('meta[name="description"]').setAttribute("content", siteDescription.replace(/\s+/g, " "));
    CampusTurnstile.configure(settings);
    const hours = settings.volunteerGraduationHours;
    $("#volunteer-graduation-hours").textContent = hours == null ? "" : hours + "h";
    window.CampusSkin?.apply(settings.siteSkin);
    applyServiceSlogans(settings);
}

const SERVICE_VISIBILITY_FIELDS = {
    forum: "forumOpen", melody: "melodyOpen", volunteer: "volunteerOpen",
    cafeteria: "cafeteriaOpen", gpa: "gpaOpen"
};
const SERVICE_NAMES_ZH = { forum: "论坛", melody: "点歌台", volunteer: "志愿服务", cafeteria: "食堂每日菜品", gpa: "成绩计算器" };

function isServiceOpen(service) {
    if (service === "home") return true;
    const field = SERVICE_VISIBILITY_FIELDS[service];
    return !field || state.settings?.[field] !== false;
}

function applyServiceVisibility() {
    Object.entries(SERVICE_VISIBILITY_FIELDS).forEach(([service]) => {
        const open = isServiceOpen(service);
        $(`#${service}-nav`)?.classList.toggle("hidden", !open);
        $$(`[data-home-service="${service}"]`).forEach((button) => button.classList.toggle("hidden", !open));
    });
}

async function loadSettings() {
    const settings = await api("/api/settings/public");
    state.settings = settings;
    applySiteIdentity(settings);
    applyServiceVisibility();
    window.CampusHome?.renderOverview();
    $("#announcement-text").textContent = settings.announcement?.replaceAll("\\n", "\n") || "";
    $("#rules-content").textContent = settings.rules;
    $("#pending-count").textContent = settings.pendingCount;
    $("#played-count").textContent = settings.playedCount;
    $("#tab-pending-count").textContent = settings.pendingCount;
    const requestLimit = settings.semesterRequestLimit;
    const reviewRequired = settings.songReviewRequired !== false;
    $("#semester-request-limit").textContent = requestLimit;
    $("#semester-request-limit-caption").textContent = requestLimit == null ? "" : `每人每学期 ${requestLimit} 首 · ${reviewRequired ? "审核后公开" : "免审核直接待播"}`;
    $("#pending-list-policy").textContent = reviewRequired
        ? "Only administrator-approved songs appear here. / 这里仅显示审核通过的歌曲。"
        : "Review is off. Submitted songs enter Up Next directly. / 当前免审核，歌曲提交后直接进入待播清单。";
    $("#song-review-tip").textContent = reviewRequired
        ? "Wait for administrator approval. / 审核通过后才会公开显示。"
        : "Review is off. / 当前免审核，提交后直接进入待播清单。";
    updateRequestState();
    updateRegistrationState();
    const forumClosed = updateForumAvailability();
    if (!forumClosed && state.activeService === "forum" && !state.forumLoaded) await loadForum();
}

function saveCookieConsent(choice) {
    if (!["necessary", "all"].includes(choice)) return;
    const consent = {
        choice,
        categories: choice === "all"
            ? ["Persistent Cookie", "Session Cookie", "Tracking Cookie", "Advertising Cookie"]
            : ["Persistent Cookie", "Session Cookie"],
        savedAt: new Date().toISOString()
    };
    try { localStorage.setItem(COOKIE_CONSENT_STORAGE_KEY, JSON.stringify(consent)); } catch { /* 浏览器禁用存储时仅在当前页面生效。 */ }
    document.documentElement.dataset.cookieConsent = choice;
    // 广告分类仅作接入预留；当前没有也不加载任何第三方跟踪或广告脚本。
    window.CampusAdvertisingCookieSlot = Object.freeze({ reserved: choice === "all", enabled: false });
    $("#cookie-banner").classList.add("hidden");
}

function initializeCookieConsent() {
    let saved = null;
    try { saved = JSON.parse(localStorage.getItem(COOKIE_CONSENT_STORAGE_KEY) || "null"); } catch { saved = null; }
    if (saved && ["necessary", "all"].includes(saved.choice)) saveCookieConsent(saved.choice);
    else $("#cookie-banner").classList.remove("hidden");
}

function readSeenUpdates() {
    try {
        const value = JSON.parse(localStorage.getItem(UPDATE_STORAGE_KEY) || "[]");
        return Array.isArray(value) ? value.filter((version) => typeof version === "string") : [];
    } catch {
        return [];
    }
}

function currentSiteVersion() {
    return state.latestUpdate?.version || state.settings?.siteVersion || "";
}

function markCurrentUpdateSeen() {
    try {
        const versions = [...new Set([...readSeenUpdates(), currentSiteVersion()])];
        localStorage.setItem(UPDATE_STORAGE_KEY, JSON.stringify(versions));
    } catch {
        // 浏览器禁用存储时仍允许查看更新日志。
    }
}

function renderLatestUpdate(release) {
    if (!release || !Array.isArray(release.items) || !release.items.length) return;
    state.latestUpdate = release;
    $("#update-version").textContent = release.version;
    const date = $("#update-date");
    date.dateTime = release.releaseDate;
    date.textContent = release.releaseDate;
    const items = release.items.map((item) => {
        const li = document.createElement("li");
        const title = document.createElement("strong");
        title.textContent = item.titleEn;
        const description = document.createElement("p");
        description.textContent = item.descriptionEn;
        const chinese = document.createElement("small");
        chinese.textContent = `${item.titleZh}：${item.descriptionZh}`;
        li.append(title, description, chinese);
        return li;
    });
    $("#update-list").replaceChildren(...items);
}

async function loadLatestUpdate() {
    try {
        renderLatestUpdate(await api("/api/updates/latest"));
    } catch {
        $("#update-list").textContent = "Updates unavailable / 暂时无法读取更新记录";
    }
}

function openUpdateDialog() {
    const dialog = $("#updates-dialog");
    dialog.scrollTop = 0;
    $("#update-version").textContent = state.latestUpdate?.version || "";
    $("#update-toast").classList.add("hidden");
    if (!dialog.open) dialog.showModal();
    dialog.scrollTop = 0;
}

function maybeShowUpdateDialog() {
    if (state.latestUpdate && !readSeenUpdates().includes(currentSiteVersion())) showUpdateToast();
}

function showUpdateToast() {
    // 自动提醒只显示左下角非模态卡片，不遮挡用户当前操作。
    $("#update-toast-version").textContent = currentSiteVersion();
    $("#update-toast").classList.remove("hidden");
}

function closeUpdateToast() {
    markCurrentUpdateSeen();
    $("#update-toast").classList.add("hidden");
}

function closeUpdateDialog() {
    markCurrentUpdateSeen();
    $("#updates-dialog").close();
}

function formatTime(value) {
    if (!value) return "—";
    return new Intl.DateTimeFormat("en-GB", {
        month: "short", day: "2-digit", hour: "2-digit", minute: "2-digit", hour12: false
    }).format(new Date(value));
}

function svgIcon(pathData, className = "") {
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("aria-hidden", "true");
    if (className) svg.setAttribute("class", className);
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", pathData);
    svg.append(path);
    return svg;
}

function formatDuration(milliseconds) {
    const seconds = Math.max(0, Math.floor((Number(milliseconds) || 0) / 1000));
    return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

function clearSelectedNeteaseTrack() {
    state.selectedTrack = null;
    const selected = $("#selected-netease-track");
    if (!selected) return;
    selected.classList.add("hidden");
    $("#netease-search-results").replaceChildren();
    $("#netease-search-status").textContent = "";
    $("#song-name").value = "";
    $("#artist").value = "";
    $("#selected-netease-cover").removeAttribute("src");
    updateRequestState();
}

function selectNeteaseTrack(track) {
    state.selectedTrack = track;
    $("#song-name").value = track.name;
    $("#artist").value = track.artist;
    $("#selected-netease-name").textContent = track.name;
    $("#selected-netease-artist").textContent = `${track.artist}${track.album ? ` · ${track.album}` : ""}`;
    const cover = $("#selected-netease-cover");
    if (track.coverUrl) cover.src = track.coverUrl;
    else cover.removeAttribute("src");
    cover.style.visibility = track.coverUrl ? "visible" : "hidden";
    $("#selected-netease-track").classList.remove("hidden");
    $("#netease-search-results").replaceChildren();
    $("#netease-search-status").textContent = "Song selected. Add a message and submit when ready. / 已选择歌曲，可填写留言后提交";
    updateRequestState();
}

function renderNeteaseSearchResults(tracks) {
    const results = $("#netease-search-results");
    results.replaceChildren();
    $("#netease-search-status").textContent = tracks.length
        ? `${tracks.length} results. Select one to continue. / 找到 ${tracks.length} 首歌曲，请选择一首`
        : "No matching songs found. Try another keyword. / 没有找到匹配歌曲，请更换关键词";
    tracks.forEach((track) => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "netease-result";
        if (track.coverUrl) {
            const cover = document.createElement("img");
            cover.src = track.coverUrl;
            cover.alt = "";
            cover.loading = "lazy";
            button.append(cover);
        } else {
            const placeholder = document.createElement("span");
            placeholder.className = "netease-result-placeholder";
            placeholder.textContent = "N";
            button.append(placeholder);
        }
        const info = document.createElement("span");
        info.className = "netease-result-info";
        const title = document.createElement("strong");
        title.textContent = track.name;
        const artist = document.createElement("span");
        artist.textContent = `${track.artist}${track.album ? ` · ${track.album}` : ""}`;
        info.append(title, artist);
        const meta = document.createElement("span");
        meta.className = "netease-result-meta";
        meta.textContent = track.fee === 1 ? `VIP · ${formatDuration(track.durationMs)}` : formatDuration(track.durationMs);
        button.append(info, meta);
        button.addEventListener("click", () => selectNeteaseTrack(track));
        results.append(button);
    });
}

async function searchNeteaseTracks() {
    if (!state.user) {
        openAuthDialog("Sign in to search and play songs. / 登录后即可搜索和播放歌曲");
        return;
    }
    const input = $("#netease-search-input");
    const query = input.value.trim();
    if (!query) {
        $("#netease-search-status").textContent = "Enter a song or artist first. / 请先输入歌曲或歌手";
        input.focus();
        return;
    }
    const button = $("#netease-search-button");
    button.disabled = true;
    $("#netease-search-status").textContent = "Searching NetEase Cloud Music… / 正在搜索网易云音乐……";
    $("#netease-search-results").replaceChildren();
    try {
        renderNeteaseSearchResults(await api(`/api/music/netease/search?query=${encodeURIComponent(query)}`));
    } catch (error) {
        $("#netease-search-status").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        button.disabled = state.settings?.requestsOpen === false || state.user?.hasSubmitted;
    }
}

function updateVolunteerAccess() {
    const allowed = Boolean(state.user?.canVolunteer);
    const teacher = state.user?.role === "teacher";
    // 教师与获权学生使用发布区；普通学生和游客只查看报名指南与项目列表。
    $("#volunteer-publisher-layout").classList.toggle("hidden", !allowed);
    $("#volunteer-form").classList.toggle("hidden", !allowed);
    $("#volunteer-teacher-tips").classList.toggle("hidden", !teacher);
    // 游客可从报名指南直接登录，已登录学生不再显示登录按钮。
    $("#volunteer-student-login").classList.toggle("hidden", Boolean(state.user));
}

function volunteerReward(reward) {
    return { CUSTOM: "Custom / 自定义", PIZZA: "Pizza / 披萨", DRINK: "Drink / 饮料", NONE: "No reward / 无奖励" }[reward] || reward;
}

async function signupForVolunteerTask(task) {
    try {
        const result = await api(`/api/volunteer/tasks/${task.id}/signup`, { method: "POST" });
        toast(result.status === "CONFIRMED" ? "Signed up successfully / 报名成功" : "Project full. You are on the waitlist / 名额已满，已加入候补");
        await loadVolunteerTasks();
    } catch (error) {
        toast(error.message, true);
        if (error.status === 401) handleError(error);
    }
}

async function cancelVolunteerSignup(task) {
    try {
        await api(`/api/volunteer/tasks/${task.id}/signup`, { method: "DELETE" });
        toast("Participation cancelled / 已取消本次参与");
        await loadVolunteerTasks();
    } catch (error) {
        toast(error.message, true);
        if (error.status === 401) handleError(error);
    }
}

function volunteerSignupButton(task) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "volunteer-signup";
    if (!state.user) {
        button.classList.add("login-required");
        button.textContent = "Sign in to join / 登录后报名";
        return button;
    }
    if (task.serviceDate < localToday.toISOString().slice(0, 10)) {
        button.textContent = "Project ended / 项目已结束";
        button.disabled = true;
    } else if (state.user.role === "student" && task.myStatus === "CONFIRMED") {
        button.classList.add("joined");
        button.textContent = "Cancel participation / 取消参与";
        button.addEventListener("click", () => cancelVolunteerSignup(task));
    } else if (state.user.role === "student" && task.myStatus === "WAITLIST") {
        button.classList.add("waitlist");
        button.textContent = "Cancel waitlist / 取消候补";
        button.addEventListener("click", () => cancelVolunteerSignup(task));
    } else if (state.user.role === "student") {
        const full = task.confirmedCount >= task.capacity;
        button.textContent = full ? "Full. Join waitlist / 已满，请等待候补" : "Sign up / 报名";
        if (full) button.classList.add("waitlist");
        button.addEventListener("click", () => signupForVolunteerTask(task));
    }
    return button;
}

async function openVolunteerParticipants(task) {
    const list = $("#volunteer-participants-list");
    list.textContent = "Loading participants… / 正在加载报名名单……";
    $("#volunteer-participants-dialog").showModal();
    try {
        const participants = await api(`/api/volunteer/tasks/${task.id}/participants`);
        list.replaceChildren();
        if (!participants.length) {
            const empty = document.createElement("p");
            empty.className = "muted";
            empty.textContent = "No participants yet. / 暂无报名记录";
            list.append(empty);
            return;
        }
        participants.forEach((participation) => {
            const row = document.createElement("div");
            row.className = "volunteer-participant-row";
            const info = document.createElement("div");
            const name = document.createElement("strong");
            name.textContent = participation.studentName;
            const status = document.createElement("small");
            status.textContent = participation.status === "CONFIRMED"
                ? `Confirmed / 正式报名 · #${participation.id}`
                : `Waitlist #${participation.position} / 候补第 ${participation.position} 位`;
            info.append(name, status);
            const remove = document.createElement("button");
            remove.type = "button";
            remove.className = "table-button danger";
            remove.textContent = "Remove / 移除";
            remove.addEventListener("click", async () => {
                if (!window.confirm(`Remove ${participation.studentName}? / 确定移除 ${participation.studentName} 的参与记录吗？`)) return;
                remove.disabled = true;
                try {
                    await api(`/api/volunteer/participants/${participation.id}`, { method: "DELETE" });
                    toast("Participant removed / 已移除参与记录");
                    await Promise.all([loadVolunteerTasks(), openVolunteerParticipants(task)]);
                } catch (error) { handleError(error); } finally { remove.disabled = false; }
            });
            row.append(info, remove);
            list.append(row);
        });
    } catch (error) {
        list.textContent = error.message;
        handleError(error);
    }
}

function volunteerTaskElement(task) {
    const article = document.createElement("article");
    article.className = "song-item volunteer-task";
    if (task.serviceDate < localToday.toISOString().slice(0, 10)) article.classList.add("volunteer-task-past");
    const date = document.createElement("div");
    date.className = "volunteer-task-date";
    const dateLabel = document.createElement("strong");
    dateLabel.textContent = task.serviceDate;
    const duration = document.createElement("small");
    duration.textContent = `${task.confirmedCount}/${task.capacity} · ${task.authorName}`;
    date.append(dateLabel, duration);
    const main = document.createElement("div");
    main.className = "song-main";
    const heading = document.createElement("div");
    heading.className = "song-title-row";
    const title = document.createElement("h3");
    title.textContent = task.title;
    heading.append(title);
    const description = document.createElement("p");
    description.className = "volunteer-task-description";
    description.textContent = task.description;
    main.append(heading, description);
    const actions = document.createElement("div");
    actions.className = "volunteer-task-actions";
    const hours = document.createElement("span");
    hours.className = "volunteer-task-reward";
    hours.textContent = `${task.durationHours}h Canadian hours / 加拿大义工时长`;
    actions.append(hours);
    const reward = document.createElement("span");
    reward.className = "volunteer-task-reward";
    reward.textContent = volunteerReward(task.reward);
    actions.append(reward);
    const ownsTask = state.user?.role === "teacher" && task.authorName === state.user.name;
    if (ownsTask) {
        const participants = document.createElement("button");
        participants.type = "button";
        participants.className = "volunteer-participants-button";
        participants.textContent = "Participants / 报名名单";
        participants.addEventListener("click", () => openVolunteerParticipants(task));
        actions.append(participants);
    } else if (state.user?.role !== "teacher") {
        actions.append(volunteerSignupButton(task));
    }
    const developer = state.user?.canMaintainAnyVolunteerTask === true;
    if (state.user?.canVolunteer && (task.authorName === state.user.name || developer)) {
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "volunteer-delete";
        remove.textContent = "Delete / 删除";
        remove.addEventListener("click", async () => {
            if (!window.confirm(`Delete ${task.title}? / 确定删除志愿项目“${task.title}”吗？`)) return;
            remove.disabled = true;
            try {
                await api(`/api/volunteer/tasks/${task.id}`, { method: "DELETE" });
                toast("Service project deleted / 志愿项目已删除");
                await loadVolunteerTasks();
            } catch (error) {
                toast(error.message, true);
                remove.disabled = false;
            }
        });
        actions.append(remove);
    }
    article.append(date, main, actions);
    return article;
}

async function loadVolunteerTasks() {
    const list = $("#volunteer-list");
    const tasks = await api("/api/volunteer/tasks");
    list.replaceChildren();
    $("#volunteer-task-count").textContent = String(tasks.length);
    // 奖励种类随项目内容变化，自定义文字分别计数。
    $("#volunteer-reward-count").textContent = String(new Set(tasks.map((task) => task.reward)).size);
    if (!tasks.length) {
        const empty = document.createElement("div");
        empty.className = "empty-state";
        empty.textContent = "No service projects yet / 暂无志愿服务项目";
        list.append(empty);
        return;
    }
    tasks.forEach((task) => list.append(volunteerTaskElement(task)));
}

function updateVolunteerRewardInput() {
    const custom = $("#volunteer-reward").value === "CUSTOM";
    $("#volunteer-custom-reward-container").classList.toggle("hidden", !custom);
    $("#volunteer-custom-reward").required = custom;
}
$("#volunteer-reward").addEventListener("change", updateVolunteerRewardInput);

$("#volunteer-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    $("#volunteer-error").textContent = "";
    try {
        await api("/api/volunteer/tasks", {
            method: "POST",
            body: JSON.stringify({
                title: $("#volunteer-title").value.trim(),
                description: $("#volunteer-description").value.trim(),
                serviceDate: $("#volunteer-date").value,
                durationHours: Number($("#volunteer-duration").value),
                reward: $("#volunteer-reward").value,
                customReward: $("#volunteer-custom-reward").value.trim(),
                capacity: Number($("#volunteer-capacity").value)
            })
        });
        form.reset();
        $("#volunteer-date").value = $("#volunteer-date").min;
        $("#volunteer-duration").value = "1";
        $("#volunteer-capacity").value = "1";
        updateVolunteerRewardInput();
        toast("Service project published / 志愿项目已发布");
        await loadVolunteerTasks();
    } catch (error) {
        $("#volunteer-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        button.disabled = false;
    }
});

function setMusicLyricsOpen(open) {
    $("#music-lyrics-panel").classList.toggle("hidden", !open);
    $("#music-lyrics-toggle").setAttribute("aria-expanded", String(open));
    $("#music-lyrics-toggle").setAttribute("aria-label", open ? "Hide lyrics / 隐藏歌词" : "Show lyrics / 显示歌词");
    if (open) updateMusicLyrics(true);
}

function resetMusicLyrics(message = "Choose a song to see its lyrics. / 播放歌曲后显示歌词") {
    state.currentLyrics = [];
    state.currentLyricIndex = -1;
    $("#music-lyrics").textContent = message;
}

function renderMusicLyrics(lines) {
    state.currentLyrics = lines;
    state.currentLyricIndex = -1;
    const container = $("#music-lyrics");
    container.replaceChildren();
    if (!lines.length) {
        container.textContent = "No lyrics are available for this song. / 这首歌曲暂无歌词";
        return;
    }
    const fragment = document.createDocumentFragment();
    lines.forEach((line, index) => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "music-lyric-line";
        button.dataset.index = String(index);
        button.setAttribute("aria-label", `Seek to ${formatDuration(line.timeMs)} / 跳转到 ${formatDuration(line.timeMs)}`);
        const original = document.createElement("span");
        original.textContent = line.text;
        button.append(original);
        if (line.translation) {
            const translation = document.createElement("small");
            translation.textContent = line.translation;
            button.append(translation);
        }
        button.addEventListener("click", () => {
            const audio = $("#netease-audio");
            if (!audio.src) return;
            audio.currentTime = line.timeMs / 1000;
            updateMusicLyrics(true);
        });
        fragment.append(button);
    });
    container.append(fragment);
    updateMusicLyrics(true);
}

async function loadMusicLyrics(id, serial) {
    resetMusicLyrics("Loading lyrics… / 正在加载歌词……");
    try {
        const result = await api(`/api/music/netease/lyrics?id=${encodeURIComponent(id)}`);
        if (serial === playNeteaseTrack.serial) renderMusicLyrics(result.lines || []);
    } catch (error) {
        if (serial !== playNeteaseTrack.serial) return;
        resetMusicLyrics("Lyrics could not be loaded. Playback is unaffected. / 歌词暂时无法加载，不影响播放");
        if (error.status === 401) handleError(error);
    }
}

function updateMusicLyrics(forceScroll = false) {
    const lines = state.currentLyrics;
    if (!lines.length) return;
    const timeMs = $("#netease-audio").currentTime * 1000;
    let low = 0;
    let high = lines.length - 1;
    let index = -1;
    while (low <= high) {
        const middle = (low + high) >> 1;
        if (lines[middle].timeMs <= timeMs) {
            index = middle;
            low = middle + 1;
        } else high = middle - 1;
    }
    if (index === state.currentLyricIndex && !forceScroll) return;
    state.currentLyricIndex = index;
    const container = $("#music-lyrics");
    container.querySelectorAll(".music-lyric-line").forEach((line, lineIndex) => {
        line.classList.toggle("active", lineIndex === index);
        if (lineIndex === index) line.setAttribute("aria-current", "true");
        else line.removeAttribute("aria-current");
    });
    if (index < 0 || $("#music-lyrics-panel").classList.contains("hidden")) return;
    const active = container.querySelector(`[data-index="${index}"]`);
    if (active) container.scrollTo({
        top: active.offsetTop - container.clientHeight / 2 + active.clientHeight / 2,
        behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth"
    });
}

function updateMusicPlayerToggle() {
    const audio = $("#netease-audio");
    const paused = audio.paused;
    $("#music-player-toggle").innerHTML = paused
        ? 'Play <span class="button-zh">播放</span>'
        : 'Pause <span class="button-zh">暂停</span>';
    $("#music-player-toggle").setAttribute("aria-label", paused ? "Play / 播放" : "Pause / 暂停");
}

function stopNeteasePlayback() {
    playNeteaseTrack.serial = (playNeteaseTrack.serial || 0) + 1;
    const audio = $("#netease-audio");
    if (!audio) return;
    audio.pause();
    audio.removeAttribute("src");
    audio.load();
    state.currentTrack = null;
    state.currentPlaybackExpiresAt = 0;
    $("#music-player").classList.add("hidden");
    setMusicLyricsOpen(false);
    resetMusicLyrics();
    $("#music-player-seek").value = "0";
    $("#music-player-current").textContent = "0:00";
    $("#music-player-duration").textContent = "0:00";
}

async function playNeteaseTrack(track, trigger) {
    if (!state.user) {
        openAuthDialog("Sign in to play songs here. / 登录后即可在站内播放歌曲");
        return;
    }
    const audio = $("#netease-audio");
    const playbackExpired = state.currentPlaybackExpiresAt > 0 && state.currentPlaybackExpiresAt <= Date.now();
    if (state.currentTrack?.neteaseSongId === track.neteaseSongId && audio.src && !playbackExpired) {
        if (audio.paused) await audio.play();
        else audio.pause();
        return;
    }
    const serial = (playNeteaseTrack.serial || 0) + 1;
    playNeteaseTrack.serial = serial;
    if (trigger) trigger.disabled = true;
    state.currentTrack = track;
    state.currentPlaybackExpiresAt = 0;
    loadMusicLyrics(track.neteaseSongId, serial);
    $("#music-player-title").textContent = track.songName;
    $("#music-player-artist").textContent = track.artist;
    const cover = $("#music-player-cover");
    if (track.coverUrl) cover.src = track.coverUrl;
    else cover.removeAttribute("src");
    cover.style.visibility = track.coverUrl ? "visible" : "hidden";
    $("#music-player-official").href = `https://music.163.com/song?id=${encodeURIComponent(track.neteaseSongId)}`;
    $("#music-player").classList.remove("hidden");
    $("#music-player-toggle").disabled = true;
    $("#music-player-current").textContent = "0:00";
    $("#music-player-duration").textContent = formatDuration(track.durationMs);
    try {
    let lastError = null;
    for (let attempt = 0; attempt < 2; attempt++) {
        try {
            const playback = await api(`/api/music/netease/play-url?id=${encodeURIComponent(track.neteaseSongId)}`);
            if (serial !== playNeteaseTrack.serial) return;
            $("#music-player-artist").textContent = track.artist + (playback.trial ? " · NetEase preview / 网易云试听" : "");
            $("#music-player-duration").textContent = formatDuration(playback.durationMs || track.durationMs);
            state.currentPlaybackExpiresAt = playback.expiresInSeconds > 0 ? Date.now() + playback.expiresInSeconds * 1000 : 0;
            audio.src = playback.url;
            await audio.play();
            lastError = null;
            break;
        } catch (error) {
            lastError = error;
            if (serial !== playNeteaseTrack.serial) return;
            const retryable = (!error.status || error.status >= 500) && error.name !== "NotAllowedError";
            if (attempt === 0 && retryable) {
                await new Promise((resolve) => setTimeout(resolve, 600));
                continue;
            }
            break;
        }
    }
    if (lastError) {
        if (serial !== playNeteaseTrack.serial) return;
        stopNeteasePlayback();
        toast(lastError.message || "Playback failed. Please try another song. / 播放失败，请尝试其他歌曲", true);
        if (lastError.status === 401) handleError(lastError);
    }
    } finally {
        if (trigger) trigger.disabled = false;
        $("#music-player-toggle").disabled = false;
    }
}

function updateNeteaseAccountUI() {
    const account = state.neteaseAccount;
    const button = $("#music-netease-account");
    button.classList.toggle("connected", account.connected);
    button.replaceChildren(document.createTextNode(account.connected ? (account.nickname || "Connected") : "NetEase"));
    const suffix = document.createElement("span");
    suffix.className = "button-zh";
    suffix.textContent = account.connected ? "已连接" : "网易云登录";
    button.append(suffix);
    button.setAttribute("aria-label", account.connected
        ? `NetEase account ${account.nickname || "connected"} / 网易云账号已连接`
        : "Connect NetEase account / 登录网易云账号");
    $("#netease-qr-view").classList.toggle("hidden", account.connected);
    $("#netease-connected-view").classList.toggle("hidden", !account.connected);
    $("#netease-account-name").textContent = account.nickname;
}

function resetNeteaseAccountState() {
    startNeteaseQrLogin.serial = (startNeteaseQrLogin.serial || 0) + 1;
    clearTimeout(startNeteaseQrLogin.timer);
    state.neteaseAccount = { connected: false, nickname: "" };
    updateNeteaseAccountUI();
    if ($("#netease-account-dialog").open) $("#netease-account-dialog").close();
}

async function loadNeteaseAccount() {
    try {
        state.neteaseAccount = await api("/api/music/netease/account");
    } catch (error) {
        state.neteaseAccount = { connected: false, nickname: "" };
        if (error.status === 401) throw error;
    }
    updateNeteaseAccountUI();
}

async function openNeteaseAccountDialog() {
    if (!state.user) {
        openAuthDialog("Sign in as a student before connecting NetEase. / 请先登录学生账号，再连接网易云账号");
        return;
    }
    updateNeteaseAccountUI();
    if (!$("#netease-account-dialog").open) $("#netease-account-dialog").showModal();
    if (!state.neteaseAccount.connected) await startNeteaseQrLogin();
}

async function startNeteaseQrLogin() {
    const serial = (startNeteaseQrLogin.serial || 0) + 1;
    startNeteaseQrLogin.serial = serial;
    clearTimeout(startNeteaseQrLogin.timer);
    const image = $("#netease-qr-image");
    image.hidden = true;
    image.removeAttribute("src");
    $("#refresh-netease-qr").disabled = true;
    $("#netease-qr-status").textContent = "Creating a secure QR code… / 正在创建安全二维码……";
    try {
        const result = await api("/api/music/netease/account/qr", { method: "POST" });
        if (serial !== startNeteaseQrLogin.serial || !$("#netease-account-dialog").open) return;
        image.src = result.qrImage;
        image.hidden = false;
        $("#netease-qr-status").textContent = "Scan with the NetEase app / 请使用网易云音乐 App 扫码";
        startNeteaseQrLogin.timer = setTimeout(() => pollNeteaseQrLogin(serial), 1800);
    } catch (error) {
        if (serial !== startNeteaseQrLogin.serial) return;
        $("#netease-qr-status").textContent = error.message;
    } finally {
        if (serial === startNeteaseQrLogin.serial) $("#refresh-netease-qr").disabled = false;
    }
}

async function pollNeteaseQrLogin(serial) {
    if (serial !== startNeteaseQrLogin.serial || !$("#netease-account-dialog").open) return;
    try {
        const result = await api("/api/music/netease/account/qr/status", { method: "POST" });
        if (serial !== startNeteaseQrLogin.serial) return;
        if (result.code === 803 && result.connected) {
            state.neteaseAccount = { connected: true, nickname: result.nickname || "" };
            updateNeteaseAccountUI();
            $("#netease-account-dialog").close();
            toast("NetEase account connected / 网易云账号已连接");
            const track = state.currentTrack;
            if (track) {
                stopNeteasePlayback();
                await playNeteaseTrack(track, null);
            }
            return;
        }
        if (result.code === 800) {
            $("#netease-qr-status").textContent = "QR code expired. Create a new one. / 二维码已过期，请重新创建";
            return;
        }
        $("#netease-qr-status").textContent = result.code === 802
            ? "Scanned. Confirm sign-in in the NetEase app. / 扫码成功，请在网易云音乐 App 中确认登录"
            : "Waiting for a scan… / 等待扫码……";
        startNeteaseQrLogin.timer = setTimeout(() => pollNeteaseQrLogin(serial), 2500);
    } catch (error) {
        if (serial !== startNeteaseQrLogin.serial) return;
        $("#netease-qr-status").textContent = `${error.message} · Retrying… / 正在重试`;
        startNeteaseQrLogin.timer = setTimeout(() => pollNeteaseQrLogin(serial), 4000);
    }
}

function closeNeteaseAccountDialog() {
    startNeteaseQrLogin.serial = (startNeteaseQrLogin.serial || 0) + 1;
    clearTimeout(startNeteaseQrLogin.timer);
    if ($("#netease-account-dialog").open) $("#netease-account-dialog").close();
}

async function disconnectNeteaseAccount() {
    const button = $("#netease-account-logout");
    button.disabled = true;
    try {
        await api("/api/music/netease/account/logout", { method: "POST" });
        resetNeteaseAccountState();
        stopNeteasePlayback();
        toast("NetEase account disconnected / 已断开网易云账号");
    } catch (error) {
        toast(error.message, true);
    } finally {
        button.disabled = false;
    }
}

function emptySongs(played) {
    const container = document.createElement("div");
    container.className = "empty-state";
    container.append(svgIcon(played ? "m5 12 4 4L19 6" : "M9 18V5l11-2v13M9 8l11-2M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0Zm11-2a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z", "empty-icon"));
    const title = document.createElement("strong");
    title.textContent = played ? "No broadcast history yet / 还没有播放历史" : "Up Next is empty / 待播清单暂时为空";
    container.append(title);
    return container;
}

function songElement(song, played, index) {
    const article = document.createElement("article");
    article.className = `song-item${played ? " played" : ""}`;
    const rank = document.createElement("div");
    rank.className = "song-rank";
    if (played) rank.append(svgIcon("m5 12 4 4L19 6"));
    else rank.textContent = String(index + 1).padStart(2, "0");
    if (song.coverUrl) {
        const cover = document.createElement("img");
        cover.className = "song-cover";
        cover.src = song.coverUrl;
        cover.alt = "";
        cover.loading = "lazy";
        article.append(rank, cover);
    } else {
        const placeholder = document.createElement("div");
        placeholder.className = "song-cover song-cover-placeholder";
        placeholder.textContent = "N";
        article.append(rank, placeholder);
    }
    const main = document.createElement("div");
    main.className = "song-main";
    const titleRow = document.createElement("div");
    titleRow.className = "song-title-row";
    const title = document.createElement("h3");
    title.textContent = song.songName;
    const artist = document.createElement("span");
    artist.textContent = song.artist;
    titleRow.append(title, artist);
    const meta = document.createElement("p");
    meta.className = "song-meta";
    meta.textContent = `${song.requesterName} · ${played ? "Played" : "Approved"} ${formatTime(played ? song.playedAt : song.reviewedAt || song.createdAt)}`;
    main.append(titleRow, meta);
    if (song.message) {
        const message = document.createElement("p");
        message.className = "song-message";
        message.textContent = song.message;
        main.append(message);
    }
    article.append(main);
    const actions = document.createElement("div");
    actions.className = "song-actions";
    if (song.neteaseSongId) {
        const play = document.createElement("button");
        play.type = "button";
        play.className = "song-play-button";
        play.innerHTML = state.user
            ? 'Play <span class="button-zh">播放</span>'
            : 'Sign in to play <span class="button-zh">登录后播放</span>';
        play.setAttribute("aria-label", `${state.user ? "Play" : "Sign in to play"} ${song.songName} / ${state.user ? "播放" : "登录后播放"}${song.songName}`);
        play.addEventListener("click", () => playNeteaseTrack(song, play));
        actions.append(play);
    }
    if (!played) {
        const vote = document.createElement("button");
        vote.type = "button";
        vote.className = `vote-button${song.votedByMe ? " voted" : ""}`;
        vote.title = song.votedByMe ? "Remove your vote / 再次点击取消投票" : "Vote for this song / 为这首歌投票";
        vote.setAttribute("aria-label", vote.title);
        vote.disabled = state.settings?.votesOpen === false;
        const heart = svgIcon("M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z", "heart");
        const count = document.createElement("span");
        count.textContent = song.votes;
        vote.append(heart, count);
        vote.addEventListener("click", async () => {
            if (!state.user) {
                openAuthDialog("Sign in to vote for songs. / 登录后即可为歌曲投票");
                return;
            }
            vote.disabled = true;
            try {
                const result = await api(`/api/songs/${song.id}/vote`, { method: "POST" });
                song.votes = result.votes;
                song.votedByMe = result.voted;
                count.textContent = result.votes;
                vote.classList.toggle("voted", result.voted);
                vote.title = result.voted ? "Remove your vote / 再次点击取消投票" : "Vote for this song / 为这首歌投票";
                vote.setAttribute("aria-label", vote.title);
                toast(result.voted ? "Vote added / 已为这首歌投上一票" : "Vote removed / 已取消投票");
            } catch (error) {
                handleError(error);
            } finally {
                vote.disabled = state.settings?.votesOpen === false;
            }
        });
        actions.append(vote);
    } else {
        const votes = document.createElement("span");
        votes.className = "song-meta";
        votes.textContent = `${song.votes} votes / 票`;
        actions.append(votes);
    }
    article.append(actions);
    return article;
}

async function loadSongs(kind) {
    const played = kind === "played";
    const list = played ? $("#played-list") : $("#pending-list");
    try {
        const songs = await api(`/api/songs?filter=${kind}`);
        list.replaceChildren();
        if (!songs.length) {
            list.append(emptySongs(played));
            return;
        }
        songs.forEach((song, index) => list.append(songElement(song, played, index)));
        } catch (error) {
        handleError(error);
    }
}

function switchPanel(panel) {
    state.activePanel = panel;
    $$(".tab").forEach((tab) => {
        const active = tab.dataset.panel === panel;
        tab.classList.toggle("active", active);
        tab.setAttribute("aria-selected", String(active));
    });
    $$(".tab-panel").forEach((element) => element.classList.toggle("hidden", element.id !== `panel-${panel}`));
    CampusMotion.segmented($(".content-tabs"), $(".content-tabs .tab.active"));
    CampusMotion.view($(`#panel-${panel}`));
    if (panel === "pending" || panel === "played") {
        loadSongs(panel);
        loadSettings().catch(handleError);
    }
}

const postIcons = {
    like: "M3 10h4v11H3zM7 10l4-5 1-3c2 0 3 1.5 3 3.5L14 9h5.4a2 2 0 0 1 2 2.5l-1.7 7.8A2.1 2.1 0 0 1 17.6 21H11l-4-1.6",
    comment: "M21 11.5a8.4 8.4 0 0 1-9 8.4 9.5 9.5 0 0 1-4-.9L3 21l1.8-4.4A8.4 8.4 0 1 1 21 11.5Z",
    repost: "m14 4 8 7-8 7v-4C8 14 4 16 2 20c.6-7.2 4.6-12 12-12Z"
};

function forumAction(kind, en, zh) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "forum-action";
    button.title = en + " / " + zh;
    button.setAttribute("aria-label", button.title);
    const label = document.createElement("span");
    label.className = "post-action-en";
    label.textContent = en;
    button.append(svgIcon(postIcons[kind]), label, zh);
    return button;
}

function postSummary(post) {
    const row = document.createElement("div");
    row.className = "post-summary";
    row.setAttribute("aria-live", "polite");
    const likes = document.createElement("span");
    likes.className = "post-reactions";
    const count = document.createElement("span");
    likes.append(svgIcon(postIcons.like), count);
    const activity = document.createElement("span");
    row.append(likes, activity);
    function refresh() {
        row.classList.toggle("hidden", !post.likes && !post.comments && !post.reposts);
        likes.classList.toggle("hidden", !post.likes);
        count.textContent = post.likes;
        likes.setAttribute("aria-label", post.likes + " likes / " + post.likes + " 个赞");
        activity.textContent = [
            post.comments && post.comments + " 条评论",
            post.reposts && post.reposts + " 次转发"
        ].filter(Boolean).join("  ·  ");
    }
    refresh();
    return { row, refresh };
}

function postOptions(header) {
    if (!canPinForumPosts() && !state.user?.forumModerator) return null;
    const menu = document.createElement("details");
    menu.className = "post-options";
    const trigger = document.createElement("summary");
    trigger.setAttribute("aria-label", "Post options / 帖子操作");
    trigger.append(svgIcon("M5 12h.1M12 12h.1M19 12h.1"));
    const panel = document.createElement("div");
    menu.append(trigger, panel);
    header.append(menu);
    panel.addEventListener("click", () => { menu.open = false; });
    menu.addEventListener("keydown", event => {
        if (event.key === "Escape") {
            menu.open = false;
            trigger.focus();
        }
    });
    return panel;
}

document.addEventListener("click", event => {
    $$("#forum-feed .post-options[open]").forEach(menu => {
        if (!menu.contains(event.target)) menu.open = false;
    });
});

function postText(post) {
    const block = document.createElement("div");
    block.className = "post-text";
    const content = document.createElement("p");
    content.className = "forum-post-content is-clamped";
    content.id = "post-content-" + post.id;
    content.textContent = post.content;
    const toggle = document.createElement("button");
    toggle.type = "button";
    toggle.className = "post-expand hidden";
    toggle.setAttribute("aria-controls", content.id);
    toggle.setAttribute("aria-expanded", "false");
    toggle.textContent = "展开全文 / See more";
    toggle.addEventListener("click", () => {
        const collapsed = content.classList.toggle("is-clamped");
        toggle.setAttribute("aria-expanded", String(!collapsed));
        toggle.textContent = collapsed ? "展开全文 / See more" : "收起 / See less";
        if (collapsed && block.getBoundingClientRect().top < 0) block.scrollIntoView({ block: "center" });
    });
    block.append(content, toggle);
    return block;
}

// Recheck when navigating from Home or switching to a narrower screen.
function measurePostText() {
    $$("#forum-feed .forum-post-content.is-clamped").forEach(content => {
        if (content.clientHeight) {
            content.nextElementSibling.classList.toggle("hidden", content.scrollHeight <= content.clientHeight + 1);
        }
    });
}
new ResizeObserver(measurePostText).observe($("#forum-feed"));

function forumCommentElement(comment) {
    const article = document.createElement("article");
    article.className = "forum-comment";
    const header = document.createElement("header");
    const author = document.createElement("strong");
    author.textContent = comment.authorName;
    const time = document.createElement("time");
    time.dateTime = comment.createdAt;
    time.textContent = formatTime(comment.createdAt);
    header.append(author, time);
    const content = document.createElement("p");
    content.textContent = comment.content;
    article.append(header, content);
    return article;
}

async function loadForumComments(postId, list, empty) {
    empty.textContent = "Loading comments… / 正在加载评论……";
    try {
        const comments = await api(`/api/forum/posts/${postId}/comments`);
        list.replaceChildren(...comments.map(forumCommentElement));
        empty.textContent = comments.length ? "" : "No comments yet. Start the conversation. / 还没有评论，来聊两句吧。";
        return comments;
    } catch (error) {
        empty.textContent = "Comments could not be loaded. / 评论暂时无法加载";
        handleError(error);
        throw error;
    }
}

function openImageViewer(url, authorName) {
    const viewer = $("#image-viewer-dialog");
    const image = $("#image-viewer-image");
    image.src = url;
    image.alt = `Image shared by ${authorName} / ${authorName} 分享的图片`;
    if (!viewer.open) viewer.showModal();
}

function postImageElement(url, authorName) {
    if (!url) return null;
    const button = document.createElement("button");
    button.type = "button";
    button.className = "forum-image-preview";
    button.setAttribute("aria-label", `Expand image shared by ${authorName} / 放大 ${authorName} 分享的图片`);
    const image = document.createElement("img");
    image.className = "forum-post-image";
    image.src = url;
    image.alt = `Image shared by ${authorName}; select to expand / ${authorName} 分享的图片，点击放大`;
    image.loading = "lazy";
    image.decoding = "async";
    button.append(image);
    button.addEventListener("click", () => openImageViewer(url, authorName));
    return button;
}

function postVideoElement(url, authorName) {
    if (!url) return null;
    const wrapper = document.createElement("div");
    wrapper.className = "forum-video-preview";
    const video = document.createElement("video");
    video.src = url;
    video.controls = true;
    video.preload = "metadata";
    video.playsInline = true;
    video.setAttribute("aria-label", `Video shared by ${authorName} / ${authorName} 分享的视频`);
    wrapper.append(video);
    return wrapper;
}

function canPinForumPosts() {
    return state.user?.canPinForum === true;
}

function forumPostElement(post) {
    const article = document.createElement("article");
    article.className = "forum-post";
    article.classList.toggle("forum-post-pinned", post.pinned);
    article.dataset.postId = post.id;

    const header = document.createElement("header");
    header.className = "forum-post-header";
    const avatar = avatarElement(post.authorAvatarUrl, post.authorName);
    const authorBlock = document.createElement("div");
    authorBlock.className = "forum-post-author";
    const author = document.createElement("strong");
    author.textContent = post.authorName;
    const time = document.createElement("time");
    time.dateTime = post.createdAt;
    time.textContent = formatTime(post.createdAt);
    const meta = document.createElement("div");
    meta.className = "post-meta";
    meta.append(time, "·", svgIcon("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM3 12h18M12 3c-5 4-5 14 0 18 5-4 5-14 0-18Z"));
    meta.title = "Public / 公开";
    authorBlock.append(author, meta);
    header.append(avatar, authorBlock);
    if (post.pinned) {
        const pinned = document.createElement("span");
        pinned.className = "forum-pinned-badge";
        const english = document.createElement("span");
        english.textContent = "Pinned / ";
        pinned.append(english, "置顶");
        header.append(pinned);
    }
    const options = postOptions(header);
    article.append(header);

    if (post.content) article.append(postText(post));
    const image = postImageElement(post.imageUrl, post.authorName);
    if (image) article.append(image);
    const video = postVideoElement(post.videoUrl, post.authorName);
    if (video) article.append(video);
    if (post.originalPost) {
        const label = document.createElement("p");
        label.className = "forum-repost-label";
        label.textContent = "Reposted / 转发";
        const original = document.createElement("div");
        original.className = "forum-original";
        const originalAuthor = document.createElement("strong");
        originalAuthor.textContent = post.originalPost.authorName;
        const originalTime = document.createElement("time");
        originalTime.dateTime = post.originalPost.createdAt;
        originalTime.textContent = formatTime(post.originalPost.createdAt);
        const originalContent = document.createElement("p");
        originalContent.textContent = post.originalPost.content;
        original.append(originalAuthor, originalTime, originalContent);
        const originalImage = postImageElement(post.originalPost.imageUrl, post.originalPost.authorName);
        if (originalImage) original.append(originalImage);
        const originalVideo = postVideoElement(post.originalPost.videoUrl, post.originalPost.authorName);
        if (originalVideo) original.append(originalVideo);
        article.append(label, original);
    }

    const actions = document.createElement("div");
    actions.className = "forum-post-actions";
    const summary = postSummary(post);
    const commentButton = forumAction("comment", "Comment", "评论");
    commentButton.setAttribute("aria-expanded", "false");
    const likeButton = forumAction("like", "Like", "点赞");
    if (post.likedByMe) {
        likeButton.title = "Unlike / 取消点赞";
        likeButton.setAttribute("aria-label", likeButton.title);
    }
    likeButton.classList.toggle("liked", post.likedByMe);
    likeButton.setAttribute("aria-pressed", String(post.likedByMe));
    const repostButton = forumAction("repost", "Share", "转发");
    repostButton.setAttribute("aria-expanded", "false");
    actions.append(likeButton, commentButton, repostButton);
    if (canPinForumPosts()) {
        const pinButton = document.createElement("button");
        pinButton.type = "button";
        pinButton.className = "forum-action forum-pin-action";
        pinButton.textContent = post.pinned ? "Unpin / 取消置顶" : "Pin / 置顶";
        pinButton.setAttribute("aria-pressed", String(post.pinned));
        pinButton.setAttribute("aria-label", `${post.pinned ? "Unpin" : "Pin"} post ${post.id} / ${post.pinned ? "取消置顶" : "置顶"}帖子 ${post.id}`);
        pinButton.addEventListener("click", async () => {
            pinButton.disabled = true;
            try {
                await api(`/api/forum/posts/${post.id}/pin`, {
                    method: "PATCH",
                    body: JSON.stringify({ pinned: !post.pinned })
                });
                await loadForum();
                toast(post.pinned ? "Post unpinned / 已取消置顶" : "Post pinned / 帖子已置顶");
            } catch (error) {
                handleError(error);
            } finally {
                pinButton.disabled = false;
            }
        });
        options.append(pinButton);
    }
    if (state.user?.forumModerator) {
        const deleteButton = document.createElement("button");
        deleteButton.type = "button";
        deleteButton.className = "forum-action forum-delete-action";
        deleteButton.textContent = "Delete / 删除";
        deleteButton.setAttribute("aria-label", `Delete post ${post.id} / 删除帖子 ${post.id}`);
        deleteButton.addEventListener("click", async () => {
            if (!window.confirm(`Delete this post by ${post.authorName}? It will disappear from the forum.\n确定删除 ${post.authorName} 的这篇帖子吗？删除后将从论坛隐藏。`)) return;
            deleteButton.disabled = true;
            try {
                await api(`/api/forum/moderation/posts/${post.id}`, { method: "DELETE" });
                await loadForum();
                toast("Post removed / 帖子已删除");
            } catch (error) {
                handleError(error);
            } finally {
                deleteButton.disabled = false;
            }
        });
        options.append(deleteButton);
    }
    article.append(summary.row, actions);

    const commentPanel = document.createElement("div");
    commentPanel.className = "forum-interaction-panel hidden";
    const commentList = document.createElement("div");
    commentList.className = "forum-comment-list";
    const emptyComments = document.createElement("p");
    emptyComments.className = "forum-empty-comments";
    const commentForm = document.createElement("form");
    commentForm.className = "forum-inline-form";
    commentForm.classList.toggle("hidden", !state.user);
    const commentLogin = document.createElement("button");
    commentLogin.type = "button";
    commentLogin.className = "secondary-button login-required";
    commentLogin.textContent = "Sign in to comment / 登录后评论";
    commentLogin.classList.toggle("hidden", Boolean(state.user));
    const commentInput = document.createElement("textarea");
    commentInput.maxLength = 500;
    commentInput.required = true;
    commentInput.placeholder = "Write a comment… / 写下你的评论……";
    commentInput.setAttribute("aria-label", "Write a comment / 评论内容");
    const commentSubmit = document.createElement("button");
    commentSubmit.type = "submit";
    commentSubmit.className = "secondary-button";
    commentSubmit.textContent = "Reply / 评论";
    const commentError = document.createElement("p");
    commentError.className = "form-error";
    commentError.setAttribute("role", "alert");
    commentForm.append(commentInput, commentSubmit);
    commentPanel.append(commentList, emptyComments, commentLogin, commentForm, commentError);

    const repostPanel = document.createElement("div");
    repostPanel.className = "forum-interaction-panel hidden";
    const repostForm = document.createElement("form");
    repostForm.className = "forum-inline-form";
    const repostInput = document.createElement("textarea");
    repostInput.maxLength = 500;
    repostInput.placeholder = "Add a message (optional)… / 添加转发留言（可选）……";
    repostInput.setAttribute("aria-label", "Repost message / 转发留言");
    const repostSubmit = document.createElement("button");
    repostSubmit.type = "submit";
    repostSubmit.className = "secondary-button";
    repostSubmit.textContent = "Share / 转发";
    const repostError = document.createElement("p");
    repostError.className = "form-error";
    repostError.setAttribute("role", "alert");
    repostForm.append(repostInput, repostSubmit);
    repostPanel.append(repostForm, repostError);
    article.append(commentPanel, repostPanel);

    commentButton.addEventListener("click", async () => {
        const opening = commentPanel.classList.contains("hidden");
        commentPanel.classList.toggle("hidden", !opening);
        repostPanel.classList.add("hidden");
        commentButton.setAttribute("aria-expanded", String(opening));
        repostButton.setAttribute("aria-expanded", "false");
        if (opening) {
            commentInput.focus();
            if (!commentPanel.dataset.loaded) {
                try {
                    await loadForumComments(post.id, commentList, emptyComments);
                    commentPanel.dataset.loaded = "true";
                } catch {
                    // 保留面板，用户可再次展开重试。
                }
            }
        }
    });

    commentForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        commentSubmit.disabled = true;
        commentError.textContent = "";
        try {
            await api(`/api/forum/posts/${post.id}/comments`, {
                method: "POST", body: JSON.stringify({ content: commentInput.value.trim() })
            });
            commentInput.value = "";
            await loadForumComments(post.id, commentList, emptyComments);
            post.comments += 1;
            summary.refresh();
            toast("Comment posted / 评论已发布");
        } catch (error) {
            commentError.textContent = error.message;
            if (error.status === 401) handleError(error);
        } finally {
            commentSubmit.disabled = false;
        }
    });

    likeButton.addEventListener("click", async () => {
        if (!state.user) {
            openAuthDialog("Sign in to like posts. / 登录后即可点赞");
            return;
        }
        likeButton.disabled = true;
        try {
            const result = await api(`/api/forum/posts/${post.id}/like`, { method: "POST" });
            post.likes = result.likes;
            post.likedByMe = result.liked;
            summary.refresh();
            likeButton.classList.toggle("liked", result.liked);
            likeButton.setAttribute("aria-pressed", String(result.liked));
            likeButton.title = result.liked ? "Unlike / 取消点赞" : "Like / 点赞";
            likeButton.setAttribute("aria-label", likeButton.title);
        } catch (error) {
            handleError(error);
        } finally {
            likeButton.disabled = false;
        }
    });

    repostButton.addEventListener("click", () => {
        if (!state.user) {
            openAuthDialog("Sign in to repost. / 登录后即可转发");
            return;
        }
        const opening = repostPanel.classList.contains("hidden");
        repostPanel.classList.toggle("hidden", !opening);
        commentPanel.classList.add("hidden");
        repostButton.setAttribute("aria-expanded", String(opening));
        commentButton.setAttribute("aria-expanded", "false");
        if (opening) repostInput.focus();
    });

    repostForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        repostSubmit.disabled = true;
        repostError.textContent = "";
        try {
            const repost = await api(`/api/forum/posts/${post.id}/repost`, {
                method: "POST", body: JSON.stringify({ content: repostInput.value.trim() })
            });
            repostInput.value = "";
            await loadForum();
            if (repost.moderationStatus === "APPROVED") {
                toast("AI approved. Reposted to Campus Forum / AI 审核通过，已转发到 校园论坛");
            } else if (repost.moderationStatus === "REJECTED") {
                toast(`Repost not published. ${repost.moderationReason}`, true);
            } else {
                toast("Repost sent to student moderators / 转发已转学生审核员，审核通过后发布");
            }
        } catch (error) {
            repostError.textContent = error.message;
            if (error.status === 401) handleError(error);
        } finally {
            repostSubmit.disabled = false;
        }
    });
    return article;
}

function emptyForum(message = "") {
    const container = document.createElement("div");
    container.className = "empty-state";
    container.append(svgIcon("M21 11.5a8.4 8.4 0 0 1-9 8.4 9.5 9.5 0 0 1-4-.9L3 21l1.8-4.4A8.4 8.4 0 1 1 21 11.5Z", "empty-icon"));
    const title = document.createElement("strong");
    title.textContent = message || "Start the first conversation / 来发布第一条校园动态";
    const text = document.createElement("span");
    text.textContent = message ? "Please try refreshing. / 请点击刷新重试。" : "Your post will appear here for every student. / 发布后，所有学生都能在这里看到。";
    container.append(title, text);
    return container;
}

function updateForumAvailability() {
    const closed = state.settings?.forumOpen === false;
    const wasClosed = state.forumClosed === true;
    state.forumClosed = closed;
    if (closed) $("#post-dialog").close();
    $("#forum-closed").classList.toggle("hidden", !closed);
    $("#forum-view .forum-layout").classList.toggle("hidden", closed);
    if (wasClosed !== closed) state.forumLoaded = false;
    return closed;
}

async function loadForum() {
    const feed = $("#forum-feed");
    if (updateForumAvailability()) {
        state.forumLoaded = true;
        feed.replaceChildren();
        feed.setAttribute("aria-busy", "false");
        return;
    }
    feed.setAttribute("aria-busy", "true");
    try {
        const posts = await api("/api/forum/posts");
        feed.replaceChildren();
        if (!posts.length) feed.append(emptyForum());
        else {
            posts.forEach((post) => feed.append(forumPostElement(post)));
            requestAnimationFrame(measurePostText);
                }
        state.forumLoaded = true;
    } catch (error) {
        if (!state.forumLoaded) feed.replaceChildren(emptyForum("Posts could not be loaded / 帖子暂时无法加载"));
        handleError(error);
    } finally {
        feed.setAttribute("aria-busy", "false");
    }
}

function moderationItem(post) {
    const item = document.createElement("article");
    item.className = "moderation-item";
    item.dataset.postId = post.id;
    const heading = document.createElement("div");
    heading.className = "moderation-item-heading";
    const author = document.createElement("strong");
    author.textContent = post.authorName;
    const time = document.createElement("time");
    time.dateTime = post.createdAt;
    time.textContent = formatTime(post.createdAt);
    heading.append(author, time);
    const content = document.createElement("p");
    content.className = "moderation-content";
    content.textContent = post.content || "Repost without an added message / 无附加留言的转发";
    item.append(heading, content);
    const moderationImage = postImageElement(post.imageUrl, post.authorName);
    if (moderationImage) item.append(moderationImage);
    const moderationVideo = postVideoElement(post.videoUrl, post.authorName);
    if (moderationVideo) item.append(moderationVideo);
    if (post.originalPost) {
        const original = document.createElement("blockquote");
        original.className = "moderation-original";
        original.textContent = `${post.originalPost.authorName}: ${post.originalPost.content}`;
        item.append(original);
    }
    const confidence = post.moderationConfidence == null ? "" : ` · ${Math.round(post.moderationConfidence * 100)}%`;
    const reason = document.createElement("p");
    reason.className = "moderation-reason";
    reason.textContent = `${post.moderationModel || "AI"}${confidence}: ${post.moderationReason || "Awaiting human review / 等待人工审核"}`;
    item.append(reason);
    const actions = document.createElement("div");
    actions.className = "moderation-actions";
    const approve = document.createElement("button");
    approve.type = "button";
    approve.className = "primary-button";
    approve.textContent = "Approve / 通过发布";
    const reject = document.createElement("button");
    reject.type = "button";
    reject.className = "secondary-button moderation-reject";
    reject.textContent = "Reject / 拒绝";
    actions.append(approve, reject);
    item.append(actions);
    const review = async (decision, button) => {
        actions.querySelectorAll("button").forEach((element) => { element.disabled = true; });
        try {
            await api(`/api/forum/moderation/posts/${post.id}`, {
                method: "PATCH",
                body: JSON.stringify({ decision, reason: "Reviewed by student moderator / 学生审核员人工复核" })
            });
            toast(decision === "APPROVED" ? "Post approved and published / 已通过并发布" : "Post rejected / 已拒绝该帖子");
            await Promise.all([loadModerationQueue(), loadForum()]);
        } catch (error) {
            handleError(error);
        } finally {
            actions.querySelectorAll("button").forEach((element) => { element.disabled = false; });
        }
    };
    approve.addEventListener("click", () => review("APPROVED", approve));
    reject.addEventListener("click", () => review("REJECTED", reject));
    return item;
}

async function loadModerationQueue() {
    if (!state.user?.forumModerator) return;
    const list = $("#moderation-list");
    list.setAttribute("aria-busy", "true");
    try {
        const posts = await api("/api/forum/moderation/queue");
        $("#moderation-count").textContent = posts.length;
        list.replaceChildren();
        if (!posts.length) {
            const empty = document.createElement("div");
            empty.className = "empty-state";
            const title = document.createElement("strong");
            title.textContent = "All caught up / 待审队列已清空";
            const text = document.createElement("span");
            text.textContent = "New uncertain posts will appear here. / AI 转交的新帖子会显示在这里。";
            empty.append(title, text);
            list.append(empty);
        } else {
            posts.forEach((post) => list.append(moderationItem(post)));
        }
    } catch (error) {
        handleError(error);
    } finally {
        list.setAttribute("aria-busy", "false");
    }
}

async function openModerationDialog() {
    if (!state.user?.forumModerator) return;
    if (!$("#moderation-dialog").open) $("#moderation-dialog").showModal();
    await loadModerationQueue();
}

function handleError(error) {
    if (error.status === 401) showLogin("Your session has expired. Please sign in again. / 登录状态已失效，请重新登录");
    toast(error.message || "Something went wrong. Please try again. / 操作失败，请稍后重试", true);
}

const IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/gif", "image/webp"]);
const VIDEO_LIMIT = 100 * 1024 * 1024;
let avatarPreviewUrl = "";

function validateImage(file, maximumBytes, label) {
    if (!file) throw new Error(`Choose an image first. / 请先选择${label}图片`);
    if (!IMAGE_TYPES.has(file.type)) throw new Error("Use JPG, PNG, GIF or WebP. / 仅支持 JPG、PNG、GIF、WebP 图片");
    if (file.size > maximumBytes) {
        const limit = maximumBytes === 1024 * 1024 ? "1M" : "2M";
        throw new Error(`${label} images are limited to ${limit}. / ${label}图片不能超过 ${limit}`);
    }
    return file;
}

async function compressImage(file, maximumDimension, maximumBytes) {
    if (!window.createImageBitmap || !document.createElement("canvas").getContext) return file;
    try {
        const bitmap = await createImageBitmap(file);
        const scale = Math.min(1, maximumDimension / Math.max(bitmap.width, bitmap.height));
        const canvas = document.createElement("canvas");
        canvas.width = Math.max(1, Math.round(bitmap.width * scale));
        canvas.height = Math.max(1, Math.round(bitmap.height * scale));
        const context = canvas.getContext("2d", { alpha: true });
        if (!context) { bitmap.close(); return file; }
        const outputType = file.type === "image/jpeg" ? "image/jpeg" : "image/png";
        if (outputType === "image/jpeg") {
            context.fillStyle = "#ffffff";
            context.fillRect(0, 0, canvas.width, canvas.height);
        }
        context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        bitmap.close();
        const blob = await new Promise((resolve) => canvas.toBlob(resolve, outputType, 0.84));
        if (!blob || blob.size > maximumBytes) return file;
        const baseName = file.name.replace(/\.[^.]+$/, "") || "image";
        return new File([blob], `${baseName}.${outputType === "image/jpeg" ? "jpg" : "png"}`, { type: outputType });
    } catch {
        return file;
    }
}

function validateVideo(file) {
    if (!file) throw new Error("Choose a video first. / 请先选择视频");
    if (!file.type.startsWith("video/")) throw new Error("Choose a valid video file. / 请选择有效的视频文件");
    if (file.size > VIDEO_LIMIT) throw new Error("Videos are limited to 100M. / 视频不能超过 100M");
    if (!file.size) throw new Error("The selected video is empty. / 所选视频为空");
    return file;
}

function resetPostVideoProgress() {
    const container = $("#post-video-upload-progress");
    container.classList.add("hidden");
    container.classList.remove("is-processing");
    container.setAttribute("aria-valuenow", "0");
    container.removeAttribute("aria-valuetext");
    $("#post-video-upload-progress-bar").style.width = "0%";
    $("#post-video-upload-status").textContent = "";
    $("#post-video-upload-percent").textContent = "0%";
}

function setPostVideoUploadProgress(loaded, total) {
    const percent = total > 0 ? Math.min(100, Math.floor(loaded / total * 100)) : 0;
    const container = $("#post-video-upload-progress");
    container.classList.remove("hidden", "is-processing");
    container.setAttribute("aria-valuenow", String(percent));
    container.setAttribute("aria-valuetext", `视频上传 ${percent}%`);
    $("#post-video-upload-progress-bar").style.width = `${percent}%`;
    $("#post-video-upload-status").textContent = `上传中 · ${(loaded / 1024 / 1024).toFixed(2)} / ${(total / 1024 / 1024).toFixed(2)} MB`;
    $("#post-video-upload-percent").textContent = `${percent}%`;
    $("#post-media-name").textContent = "正在上传视频，请不要关闭页面……";
}

function setPostVideoProcessing() {
    const container = $("#post-video-upload-progress");
    container.classList.remove("hidden");
    container.classList.add("is-processing");
    container.setAttribute("aria-valuenow", "100");
    container.setAttribute("aria-valuetext", "视频上传完成，正在校验并提交学生审核");
    $("#post-video-upload-progress-bar").style.width = "100%";
    $("#post-video-upload-status").textContent = "上传完成，正在校验并提交审核……";
    $("#post-video-upload-percent").textContent = "100%";
    $("#post-media-name").textContent = "视频无需转码，正在送交学生审核员，请稍候……";
}

function clearPostImage() {
    if (state.postImage?.previewUrl) URL.revokeObjectURL(state.postImage.previewUrl);
    state.postImage = null;
    $("#post-image").value = "";
    $("#post-image-preview").classList.add("hidden");
    $("#post-image-preview-image").removeAttribute("src");
    if (!state.postVideo) $("#post-media-name").textContent = "";
}

function clearPostVideo() {
    resetPostVideoProgress();
    if (state.postVideo?.previewUrl) URL.revokeObjectURL(state.postVideo.previewUrl);
    state.postVideo = null;
    $("#post-video").value = "";
    const preview = $("#post-video-preview-video");
    preview.pause();
    preview.removeAttribute("src");
    preview.load();
    $("#post-video-preview").classList.add("hidden");
    if (!state.postImage) $("#post-media-name").textContent = "";
}

function closeAccountMenu() {
    $("#account-menu").classList.add("hidden");
    $("#header-profile-button").setAttribute("aria-expanded", "false");
}

function openAvatarDialog() {
    if (!state.user) {
        openAuthDialog();
        return;
    }
    closeAccountMenu();
    $("#avatar-form").reset();
    state.avatarImage = null;
    $("#avatar-error").textContent = "";
    if (avatarPreviewUrl) URL.revokeObjectURL(avatarPreviewUrl);
    avatarPreviewUrl = "";
    applyAvatar($("#avatar-dialog-preview"), state.user.avatarUrl, state.user.name);
    if (!$("#avatar-dialog").open) $("#avatar-dialog").showModal();
}

async function openProfileDialog() {
    if (!state.user) {
        openAuthDialog();
        return;
    }
    closeAccountMenu();
    try {
        const profile = await api("/api/profile");
        $("#profile-age").textContent = profile.age == null ? "—" : profile.age;
        $("#profile-birth-date").value = profile.birthDate || "";
        $("#profile-signature").value = profile.signature || "";
        $("#profile-signature-length").textContent = [...$("#profile-signature").value].length;
        $("#profile-error").textContent = "";
        if (!$("#profile-dialog").open) $("#profile-dialog").showModal();
    } catch (error) {
        handleError(error);
    }
}

CampusPassword.bind(api, session => {
    state.csrf = session.csrfToken;
    state.user = session;
    CampusPassword.sync(session);
    window.CampusGpa.setSession(session);
    $("#header-profile-button").focus();
    toast("Password saved / 密码已保存");
});
$("#account-password-button").addEventListener("click", () => {
    closeAccountMenu();
    CampusPassword.open();
});
$("#account-profile-button").addEventListener("click", openProfileDialog);
$("#close-profile").addEventListener("click", () => $("#profile-dialog").close());
$("#profile-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#profile-signature").addEventListener("input", (event) => {
    $("#profile-signature-length").textContent = [...event.target.value].length;
});
$("#profile-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = $("#save-profile");
    button.disabled = true;
    $("#profile-error").textContent = "";
    try {
        const profile = await api("/api/profile", {
            method: "PATCH",
            body: JSON.stringify({
                birthDate: $("#profile-birth-date").value || null,
                signature: $("#profile-signature").value.trim()
            })
        });
        $("#profile-age").textContent = profile.age == null ? "—" : profile.age;
        $("#profile-signature").value = profile.signature || "";
        $("#profile-dialog").close();
        toast("Personal information saved / 个人信息已保存");
    } catch (error) {
        $("#profile-error").textContent = error.message;
    } finally {
        button.disabled = false;
    }
});

$("#header-login-button").addEventListener("click", () => openAuthDialog());
$("#close-auth").addEventListener("click", () => $("#auth-dialog").close());
$("#auth-dialog").addEventListener("close", () => {
    $$("#auth-dialog input[type=password]").forEach(input => { input.value = ""; });
});
$("#auth-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
document.addEventListener("click", (event) => {
    if (event.target.closest(".login-required")) {
        event.target.closest("dialog")?.close();
        openAuthDialog();
    }
    if (!event.target.closest(".header-account")) closeAccountMenu();
});
document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape" || $("#account-menu").classList.contains("hidden")) return;
    closeAccountMenu();
    $("#header-profile-button").focus();
});
$("#post-image-button").addEventListener("click", () => $("#post-image").click());
$("#post-video-button").addEventListener("click", () => {
    if (!state.user?.videoUploader) {
        window.alert("您没有权限发布视频，请联系管理员");
        return;
    }
    $("#post-video").click();
});
$("#remove-post-image").addEventListener("click", clearPostImage);
$("#remove-post-video").addEventListener("click", clearPostVideo);
$("#post-image").addEventListener("change", async (event) => {
    try {
        const selected = validateImage(event.target.files[0], 2 * 1024 * 1024, "Post");
        $("#post-media-name").textContent = "Compressing image… / 正在压缩图片……";
        const file = await compressImage(selected, 1600, 2 * 1024 * 1024);
        clearPostVideo();
        clearPostImage();
        const previewUrl = URL.createObjectURL(file);
        state.postImage = { file, previewUrl };
        $("#post-image-preview-image").src = previewUrl;
        $("#post-image-preview").classList.remove("hidden");
        $("#post-media-name").textContent = `${file.name} · ${(file.size / 1024).toFixed(0)} KB · 已压缩，服务端将再次优化`;
        $("#post-error").textContent = "";
    } catch (error) {
        clearPostImage();
        $("#post-error").textContent = error.message;
    }
});
$("#post-video").addEventListener("change", (event) => {
    try {
        const file = validateVideo(event.target.files[0]);
        clearPostImage();
        clearPostVideo();
        const previewUrl = URL.createObjectURL(file);
        state.postVideo = { file, previewUrl };
        $("#post-video-preview-video").src = previewUrl;
        $("#post-video-preview").classList.remove("hidden");
        $("#post-media-name").textContent = `${file.name} · ${(file.size / 1024 / 1024).toFixed(2)}M · 原画直传，不压缩`;
        $("#post-error").textContent = "";
    } catch (error) {
        clearPostVideo();
        $("#post-error").textContent = error.message;
    }
});
$("#close-image-viewer").addEventListener("click", () => $("#image-viewer-dialog").close());
$("#image-viewer-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#image-viewer-dialog").addEventListener("close", () => $("#image-viewer-image").removeAttribute("src"));
$("#account-avatar-button").addEventListener("click", openAvatarDialog);
$("#header-profile-button").addEventListener("click", () => {
    const opening = $("#account-menu").classList.contains("hidden");
    $("#account-menu").classList.toggle("hidden", !opening);
    $("#header-profile-button").setAttribute("aria-expanded", String(opening));
});
$("#close-avatar").addEventListener("click", () => $("#avatar-dialog").close());
$("#avatar-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#avatar-file").addEventListener("change", async (event) => {
    try {
        const selected = validateImage(event.target.files[0], 1024 * 1024, "Avatar");
        const file = await compressImage(selected, 256, 1024 * 1024);
        state.avatarImage = file;
        if (avatarPreviewUrl) URL.revokeObjectURL(avatarPreviewUrl);
        avatarPreviewUrl = URL.createObjectURL(file);
        applyAvatar($("#avatar-dialog-preview"), avatarPreviewUrl, state.user?.name);
        $("#avatar-error").textContent = "";
    } catch (error) {
        event.target.value = "";
        state.avatarImage = null;
        applyAvatar($("#avatar-dialog-preview"), state.user?.avatarUrl, state.user?.name);
        $("#avatar-error").textContent = error.message;
    }
});
$("#avatar-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = $("#save-avatar");
    button.disabled = true;
    $("#avatar-error").textContent = "";
    try {
        const file = state.avatarImage || validateImage($("#avatar-file").files[0], 1024 * 1024, "Avatar");
        const body = new FormData();
        body.append("file", file);
        const result = await api("/api/profile/avatar", { method: "POST", body });
        state.user.avatarUrl = result.avatarUrl;
        updateAuthUI();
        $("#avatar-dialog").close();
        await loadForum();
        toast("Avatar updated / 头像已更换");
    } catch (error) {
        $("#avatar-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        button.disabled = false;
    }
});

$("#login-tab").addEventListener("click", () => switchAuthPanel("login"));
$("#register-tab").addEventListener("click", () => switchAuthPanel("register"));
$("#teacher-tab").addEventListener("click", () => switchAuthPanel("teacher"));
const localToday = new Date();
localToday.setMinutes(localToday.getMinutes() - localToday.getTimezoneOffset());
$("#register-birth-date").max = localToday.toISOString().slice(0, 10);
$("#profile-birth-date").max = localToday.toISOString().slice(0, 10);
$("#volunteer-date").min = localToday.toISOString().slice(0, 10);
$("#volunteer-date").value = $("#volunteer-date").min;

$("#login-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button[type=submit]");
    button.disabled = true;
    $("#login-error").textContent = "";
    let succeeded = false;
    try {
        const turnstileToken = await requireTurnstile("login");
        const session = await api("/api/auth/student/login", {
            method: "POST",
            body: JSON.stringify({ name: $("#student-name").value.trim(), password: $("#student-password").value, turnstileToken })
        });
        state.csrf = session.csrfToken;
        await showApp(session);
        succeeded = true;
    } catch (error) {
        $("#login-error").textContent = error.message;
    } finally {
        // 成功后移除隐藏实例；失败则生成新挑战，避免复用旧令牌。
        if (succeeded) CampusTurnstile.remove("login-turnstile");
        else resetTurnstile("login");
        button.disabled = false;
    }
});

$("#register-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    $("#register-error").textContent = "";
    let succeeded = false;
    try {
        const password = $("#register-password").value;
        CampusPassword.validate(password, $("#register-confirm-password").value);
        const turnstileToken = await requireTurnstile("register");
        const session = await api("/api/auth/student/register", {
            method: "POST",
            body: JSON.stringify({
                name: $("#register-name").value.trim(),
                birthDate: $("#register-birth-date").value,
                password,
                turnstileToken
            })
        });
        state.csrf = session.csrfToken;
        form.reset();
        await showApp(session);
        succeeded = true;
        toast("Registration complete. Welcome! / 注册成功，欢迎加入");
    } catch (error) {
        if (error.status === 403) {
            state.settings = { ...state.settings, registrationOpen: false };
            updateRegistrationState();
        }
        $("#register-error").textContent = error.message;
    } finally {
        if (succeeded) CampusTurnstile.remove("register-turnstile");
        else resetTurnstile("register");
        button.disabled = state.settings?.registrationOpen === false;
    }
});

$("#teacher-login-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button[type=submit]");
    button.disabled = true;
    $("#teacher-login-error").textContent = "";
    let succeeded = false;
    try {
        const turnstileToken = await requireTurnstile("teacher");
        const session = await api("/api/auth/teacher/login", {
            method: "POST",
            body: JSON.stringify({
                name: $("#teacher-name").value.trim(),
                password: $("#teacher-password").value,
                turnstileToken
            })
        });
        state.csrf = session.csrfToken;
        await showApp(session);
        succeeded = true;
        toast("Welcome, teacher / 教师登录成功");
    } catch (error) {
        $("#teacher-login-error").textContent = error.message;
    } finally {
        if (succeeded) CampusTurnstile.remove("teacher-turnstile");
        else resetTurnstile("teacher");
        button.disabled = false;
    }
});

$("#logout-button").addEventListener("click", async () => {
    closeAccountMenu();
    try {
        await api("/api/auth/logout", { method: "POST" });
        state.csrf = "";
        $("#login-form").reset();
        await showGuest();
        toast("Signed out. You can keep browsing as a guest. / 已退出登录，可继续以游客身份浏览");
    } catch (error) {
        handleError(error);
    }
});

$("#forum-nav").addEventListener("click", () => switchService("forum"));
$("#melody-nav").addEventListener("click", () => switchService("melody"));
$("#volunteer-nav").addEventListener("click", () => switchService("volunteer"));
$("#cafeteria-nav").addEventListener("click", () => switchService("cafeteria"));
$("#home-nav").addEventListener("click", () => switchService("home"));
$("#gpa-nav").addEventListener("click", () => switchService("gpa"));
$("#volunteer-refresh").addEventListener("click", () => loadVolunteerTasks().catch(handleError));
document.addEventListener("campus:gpa-session", (event) => {
    const session = event.detail || { role: "guest", csrfToken: "" };
    state.csrf = session.csrfToken || "";
    if (session.role === "student" || session.role === "teacher") {
        state.user = { ...(state.user || {}), ...session };
        startSessionMonitor();
    } else {
        clearInterval(sessionMonitor);
        sessionMonitor = null;
        state.user = null;
        state.forumLoaded = false;
    }
    updateAuthUI();
});
const postDialog = $("#post-dialog");
$("#open-post-dialog").addEventListener("click", () => {
    if (!state.user || state.forumClosed) return;
    postDialog.showModal();
    $("#post-content").focus({ preventScroll: true });
});
$("#close-post-dialog").addEventListener("click", () => postDialog.close());
postDialog.addEventListener("click", event => {
    if (event.target === postDialog && !$("#submit-post").disabled) postDialog.close();
});
postDialog.addEventListener("cancel", event => {
    if ($("#submit-post").disabled) event.preventDefault();
});
postDialog.addEventListener("close", () => {
    $("#post-video-preview-video").pause();
    if (state.user && state.activeService === "forum") $("#open-post-dialog").focus({ preventScroll: true });
});
$("#forum-moderation-link").addEventListener("click", openModerationDialog);
$("#close-moderation").addEventListener("click", () => $("#moderation-dialog").close());
$("#refresh-moderation").addEventListener("click", loadModerationQueue);
$("#moderation-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#post-content").addEventListener("input", (event) => $("#post-length").textContent = event.target.value.length);
$("#forum-refresh").addEventListener("click", async () => {
    await loadForum();
    toast("Forum refreshed / 论坛已刷新");
});
$("#post-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const controls = [...postDialog.querySelectorAll("button:enabled, input:enabled, textarea:enabled")];
    controls.forEach((control) => { control.disabled = true; });
    const videoFile = state.postVideo?.file || null;
    $("#post-error").textContent = "";
    try {
        const content = $("#post-content").value.trim();
        if (!content && !state.postImage && !state.postVideo) throw new Error("Write something or add media. / 请填写帖子内容或添加图片、视频");
        if (state.postImage && state.postVideo) throw new Error("Choose either one image or one video. / 请只选择一张图片或一个视频");
        const body = new FormData();
        body.append("content", content);
        if (state.postImage) body.append("image", validateImage(state.postImage.file, 2 * 1024 * 1024, "Post"));
        if (videoFile) {
            body.append("video", validateVideo(videoFile));
            setPostVideoUploadProgress(0, videoFile.size);
        }
        const post = videoFile ? await uploadWithProgress("/api/forum/posts", {
            method: "POST",
            body,
            onProgress: setPostVideoUploadProgress,
            onUploadComplete: setPostVideoProcessing
        }) : await api("/api/forum/posts", { method: "POST", body });
        form.reset();
        clearPostImage();
        clearPostVideo();
        $("#post-length").textContent = "0";
        postDialog.close();
        await loadForum();
        if (post.moderationStatus === "APPROVED") {
            toast("AI approved. Posted to Campus Forum / AI 审核通过，帖子已发布");
        } else if (post.moderationStatus === "REJECTED") {
            toast(`Not published: ${post.moderationReason} / 帖子未发布`, true);
        } else {
            toast("Sent to student moderators. It will publish after approval. / 已转学生审核员，审核通过后发布");
        }
    } catch (error) {
        if (videoFile) {
            resetPostVideoProgress();
            $("#post-media-name").textContent = `${videoFile.name} · 上传未完成，请重试`;
        }
        $("#post-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        controls.forEach((control) => { control.disabled = false; });
    }
});

$("#netease-search-button").addEventListener("click", searchNeteaseTracks);
$("#netease-search-input").addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
        event.preventDefault();
        searchNeteaseTracks();
    }
});
$("#change-netease-track").addEventListener("click", () => {
    $("#netease-search-input").focus();
    $("#netease-search-status").textContent = "Search again, then choose a replacement. / 重新搜索后选择其他歌曲";
});
$("#netease-audio").addEventListener("play", updateMusicPlayerToggle);
$("#netease-audio").addEventListener("pause", updateMusicPlayerToggle);
$("#netease-audio").addEventListener("ended", updateMusicPlayerToggle);
$("#netease-audio").addEventListener("timeupdate", () => {
    const audio = $("#netease-audio");
    const duration = Number.isFinite(audio.duration) ? audio.duration : (state.currentTrack?.durationMs || 0) / 1000;
    $("#music-player-current").textContent = formatDuration(audio.currentTime * 1000);
    $("#music-player-duration").textContent = formatDuration(duration * 1000);
    $("#music-player-seek").value = duration > 0 ? String(Math.min(1000, Math.round(audio.currentTime / duration * 1000))) : "0";
    updateMusicLyrics();
});
$("#music-player-toggle").addEventListener("click", async () => {
    const audio = $("#netease-audio");
    if (!audio.src && state.currentTrack) {
        await playNeteaseTrack(state.currentTrack, null);
        return;
    }
    try {
        if (audio.paused) await audio.play();
        else audio.pause();
    } catch {
        toast("Playback could not start. Please try again. / 播放无法开始，请重试", true);
    }
});
$("#music-player-seek").addEventListener("input", (event) => {
    const audio = $("#netease-audio");
    if (Number.isFinite(audio.duration) && audio.duration > 0) {
        audio.currentTime = Number(event.target.value) / 1000 * audio.duration;
    }
});
$("#music-player-close").addEventListener("click", stopNeteasePlayback);
$("#music-lyrics-toggle").addEventListener("click", () => {
    setMusicLyricsOpen($("#music-lyrics-panel").classList.contains("hidden"));
});
$("#music-lyrics-close").addEventListener("click", () => setMusicLyricsOpen(false));
$("#music-netease-account").addEventListener("click", openNeteaseAccountDialog);
$("#refresh-netease-qr").addEventListener("click", startNeteaseQrLogin);
$("#close-netease-account").addEventListener("click", closeNeteaseAccountDialog);
$("#netease-account-logout").addEventListener("click", disconnectNeteaseAccount);
$("#netease-account-dialog").addEventListener("close", () => {
    startNeteaseQrLogin.serial = (startNeteaseQrLogin.serial || 0) + 1;
    clearTimeout(startNeteaseQrLogin.timer);
});
$("#netease-account-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) closeNeteaseAccountDialog();
});
$("#netease-audio").addEventListener("error", () => {
    if ($("#netease-audio").getAttribute("src")) toast("Audio failed to load. The NetEase link may have expired; please try again. / 音频加载失败，网易云链接可能已过期，请重试", true);
});

$("#song-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = $("#submit-song");
    button.disabled = true;
    $("#song-error").textContent = "";
    try {
        if (!state.selectedTrack) throw new Error("Search and select a NetEase song first. / 请先搜索并选择网易云歌曲");
        const result = await api("/api/songs", {
            method: "POST",
            body: JSON.stringify({
                songName: $("#song-name").value.trim(),
                artist: $("#artist").value.trim(),
                message: $("#message").value.trim(),
                neteaseSongId: state.selectedTrack.id
            })
        });
        state.user.hasSubmitted = true;
        state.user.submissionReviewStatus = result.reviewStatus || "PENDING";
        state.user.semesterSubmissionCount = Number(result.semesterSubmissionCount)
            || (Number(state.user.semesterSubmissionCount) || 0) + 1;
        state.user.semesterRequestLimit = Number(result.semesterRequestLimit) || state.user.semesterRequestLimit || 1;
        state.user.semesterKey = result.semesterKey || state.user.semesterKey;
        state.user.semesterLabel = result.semesterLabel || state.user.semesterLabel;
        form.reset();
        clearSelectedNeteaseTrack();
        $("#message-length").textContent = "0";
        updateRequestState();
        await Promise.all([loadSettings(), loadSongs("pending")]);
        toast(result.message || "Request submitted. Awaiting admin approval. / 点歌已提交，等待管理员审核");
    } catch (error) {
        if (error.status === 409) {
            // 提交冲突时以服务端状态为准，投稿可能已被管理员审核。
            const session = await api("/api/auth/session");
            state.user.hasSubmitted = Boolean(session.hasSubmitted);
            state.user.submissionReviewStatus = session.submissionReviewStatus || null;
            state.user.semesterSubmissionCount = Number(session.semesterSubmissionCount) || 0;
            state.user.semesterRequestLimit = Number(session.semesterRequestLimit) || 1;
            state.user.semesterKey = session.semesterKey || "";
            state.user.semesterLabel = session.semesterLabel || "";
            updateRequestState();
        }
        $("#song-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        updateRequestState();
    }
});

$("#message").addEventListener("input", (event) => $("#message-length").textContent = event.target.value.length);
$$(".tab").forEach((tab) => tab.addEventListener("click", () => switchPanel(tab.dataset.panel)));
$$(".refresh-button").forEach((button) => button.addEventListener("click", async () => {
    await Promise.all([loadSongs(state.activePanel), loadSettings()]);
    toast("Playlist refreshed / 列表已刷新");
}));
$("#view-my-queue").addEventListener("click", () => switchPanel("pending"));
$("#rules-button").addEventListener("click", () => $("#rules-dialog").showModal());
$("#volunteer-guide-button").addEventListener("click", () => $("#volunteer-guide-dialog").showModal());
$("#close-volunteer-guide").addEventListener("click", () => $("#volunteer-guide-dialog").close());
$("#volunteer-guide-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#close-volunteer-participants").addEventListener("click", () => $("#volunteer-participants-dialog").close());
$("#volunteer-participants-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#close-rules").addEventListener("click", () => $("#rules-dialog").close());
$("#rules-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#updates-button").addEventListener("click", openUpdateDialog);
$("#update-toast-close").addEventListener("click", closeUpdateToast);
$("#update-toast-view").addEventListener("click", () => {
    markCurrentUpdateSeen();
    openUpdateDialog();
});
$("#close-updates").addEventListener("click", closeUpdateDialog);
$("#updates-dialog").addEventListener("close", markCurrentUpdateSeen);
$("#updates-dialog").addEventListener("cancel", markCurrentUpdateSeen);
$("#updates-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) closeUpdateDialog();
});

$("#cookie-necessary").addEventListener("click", () => saveCookieConsent("necessary"));
$("#cookie-all").addEventListener("click", () => saveCookieConsent("all"));
$("#cookie-settings-button").addEventListener("click", () => $("#cookie-banner").classList.remove("hidden"));

(async function initialize() {
    initializeCookieConsent();
    try {
        const settings = await api("/api/settings/public");
        state.settings = settings;
        applySiteIdentity(settings);
        $("#rules-content").textContent = settings.rules;
        await loadLatestUpdate();
        const session = await api("/api/auth/session");
        state.csrf = session.csrfToken;
        if (session.role === "student") await showApp(session);
        else await showGuest();
        const view = new URLSearchParams(window.location.search).get("view");
        if (view === "guidelines") {
            $("#rules-dialog").showModal();
        } else if (view === "updates") {
            openUpdateDialog();
        } else {
            maybeShowUpdateDialog();
        }
    } catch (error) {
        showLogin("Unable to connect. Please refresh and try again. / 系统暂时无法连接，请稍后刷新重试");
        toast(error.message, true);
    }
})();

// 点歌审核员专用界面：与主站脚本一并加载，避免独立文件初始化时序差异。
(() => {
    const moderationState = { songs: [], selected: new Set() };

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

    function actionButton(label, className, handler) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = `table-button ${className || ""}`.trim();
        button.textContent = label;
        button.addEventListener("click", () => handler(button));
        return button;
    }

    function checkboxCell(song) {
        const cell = document.createElement("td");
        cell.className = "bulk-select-col";
        const checkbox = document.createElement("input");
        checkbox.type = "checkbox";
        checkbox.className = "bulk-checkbox";
        checkbox.dataset.songModerationSelect = String(song.id);
        checkbox.setAttribute("aria-label", `Select ${song.songName} / 选择 ${song.songName}`);
        checkbox.checked = moderationState.selected.has(song.id);
        checkbox.addEventListener("change", () => {
            if (checkbox.checked) moderationState.selected.add(song.id);
            else moderationState.selected.delete(song.id);
            updateBulkState();
        });
        cell.append(checkbox);
        return cell;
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
        student.append(name);
        const message = document.createElement("td");
        message.className = "message-cell";
        message.textContent = song.message || "—";
        const votes = document.createElement("td");
        votes.textContent = String(song.votes);
        const status = document.createElement("td");
        status.append(statusElement(song));
        const reviewer = document.createElement("td");
        reviewer.className = "reviewer-cell";
        reviewer.textContent = song.reviewedBy || (song.reviewStatus === "PENDING" ? "待审核" : "历史记录未记录");
        const submitted = document.createElement("td");
        submitted.textContent = formatTime(song.createdAt);
        const actions = document.createElement("td");
        const group = document.createElement("div");
        group.className = "table-actions";
        if (song.neteaseSongId) {
            group.append(actionButton("Preview / 试听", "preview", (button) => playNeteaseTrack(song, button)));
        }

        const review = (statusValue, button) => {
            button.disabled = true;
            (async () => {
                try {
                    await api(`/api/song-moderation/songs/${song.id}/review`, {
                        method: "PATCH", body: JSON.stringify({ status: statusValue })
                    });
                    toast(statusValue === "APPROVED" ? "Approved and added to Up Next / 已通过并加入待播清单" : "Request rejected / 已拒绝该点歌");
                    await loadSongModerationQueue();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            })();
        };
        if (!song.played && song.reviewStatus !== "APPROVED") {
            group.append(actionButton("Approve / 通过", "approve", (button) => review("APPROVED", button)));
        }
        if (!song.played && song.reviewStatus !== "REJECTED") {
            group.append(actionButton("Reject / 拒绝", "danger", (button) => review("REJECTED", button)));
        }
        if (song.reviewStatus === "APPROVED") {
            group.append(actionButton(song.played ? "Return / 恢复待播" : "Mark played / 标记已播", "", async (button) => {
                button.disabled = true;
                try {
                    await api(`/api/song-moderation/songs/${song.id}/played`, {
                        method: "PATCH", body: JSON.stringify({ played: !song.played })
                    });
                    toast(song.played ? "Returned to Up Next / 已恢复为待播放" : "Marked as played / 已标记为已播放");
                    await loadSongModerationQueue();
                } catch (error) { handleError(error); } finally { button.disabled = false; }
            }));
        }
        group.append(actionButton("Delete / 删除", "danger", async (button) => {
            if (!window.confirm(`Delete “${song.songName}”? This lets the student submit again.\n确定删除这首点歌吗？删除后该学生可以重新点歌。`)) return;
            button.disabled = true;
            try {
                await api(`/api/song-moderation/songs/${song.id}`, { method: "DELETE" });
                toast("Request deleted / 点歌记录已删除");
                await loadSongModerationQueue();
            } catch (error) { handleError(error); } finally { button.disabled = false; }
        }));
        actions.append(group);
        row.append(checkboxCell(song), songCell, student, message, votes, status, reviewer, submitted, actions);
        return row;
    }

    function updateBulkState() {
        $("#song-moderation-selected-count").textContent = `${moderationState.selected.size} selected / 已选 ${moderationState.selected.size} 项`;
        $("#song-moderation-bulk-apply").disabled = moderationState.selected.size === 0;
        const boxes = [...document.querySelectorAll("[data-song-moderation-select]")];
        const all = boxes.length > 0 && boxes.every((box) => box.checked);
        $("#song-moderation-select-all").checked = all;
        $("#song-moderation-select-all").indeterminate = !all && boxes.some((box) => box.checked);
    }

    async function loadSongPolicy() {
        if (!state.user?.songModerator) return;
        const policy = await api("/api/song-moderation/policy");
        $("#song-review-required").checked = policy.reviewRequired !== false;
        $("#semester-request-limit-input").value = Number(policy.semesterRequestLimit) || 1;
        $("#song-semester-label").textContent = `${policy.semesterLabel || "当前学期"} · ${policy.semesterKey || ""}`;
    }

    $("#song-moderation-policy-form").addEventListener("submit", async (event) => {
        event.preventDefault();
        if (!state.user?.songModerator) return;
        const button = $("#save-song-policy");
        const message = $("#song-policy-message");
        button.disabled = true;
        message.textContent = "";
        try {
            const result = await api("/api/song-moderation/policy", {
                method: "PATCH",
                body: JSON.stringify({
                    reviewRequired: $("#song-review-required").checked,
                    semesterRequestLimit: Number($("#semester-request-limit-input").value)
                })
            });
            const autoApproved = Number(result.autoApprovedCount) || 0;
            message.textContent = `设置已保存；本次自动通过 ${autoApproved} 首待审核歌曲。`;
            await Promise.all([loadSongPolicy(), loadSongModerationQueue(), loadSettings(), loadSongs("pending")]);
        } catch (error) {
            message.textContent = error.message;
            handleError(error);
        } finally {
            button.disabled = false;
        }
    });

    async function loadSongModerationQueue() {
        if (!state.user?.songModerator) return;
        const filter = $("#song-moderation-filter").value;
        const query = encodeURIComponent($("#song-moderation-search").value.trim());
        const tbody = $("#song-moderation-list");
        tbody.setAttribute("aria-busy", "true");
        try {
            const songs = await api(`/api/song-moderation/songs?filter=${filter}&query=${query}`);
            moderationState.songs = songs;
            moderationState.selected.clear();
            tbody.replaceChildren();
            if (!songs.length) {
                const row = document.createElement("tr");
                const empty = document.createElement("td");
                empty.colSpan = 9;
                empty.className = "table-empty";
                empty.textContent = "No matching requests / 没有找到符合条件的点歌记录";
                row.append(empty);
                tbody.append(row);
            } else {
                songs.forEach((song) => tbody.append(songRow(song)));
            }
            updateBulkState();
        } catch (error) { handleError(error); } finally {
            tbody.setAttribute("aria-busy", "false");
        }
    }

    async function openSongModerationDialog() {
        if (!state.user?.songModerator) return;
        if (!$("#song-moderation-dialog").open) $("#song-moderation-dialog").showModal();
        await Promise.all([loadSongPolicy(), loadSongModerationQueue()]);
    }

    function updateSongModeratorAccess() {
        const active = Boolean(state.user?.songModerator);
        $("#song-moderation-link").classList.toggle("hidden", !active);
        if (!active && $("#song-moderation-dialog").open) $("#song-moderation-dialog").close();
    }

    $("#song-moderation-link").addEventListener("click", openSongModerationDialog);
    $("#close-song-moderation").addEventListener("click", () => $("#song-moderation-dialog").close());
    $("#song-moderation-dialog").addEventListener("click", (event) => {
        if (event.target === event.currentTarget) event.currentTarget.close();
    });
    $("#refresh-song-moderation").addEventListener("click", () => Promise.all([loadSongPolicy(), loadSongModerationQueue()]));
    $("#song-moderation-filter").addEventListener("change", loadSongModerationQueue);
    $("#song-moderation-search-button").addEventListener("click", loadSongModerationQueue);
    $("#song-moderation-search").addEventListener("keydown", (event) => {
        if (event.key === "Enter") { event.preventDefault(); loadSongModerationQueue(); }
    });
    $("#song-moderation-select-all").addEventListener("change", (event) => {
        document.querySelectorAll("[data-song-moderation-select]").forEach((box) => {
            box.checked = event.target.checked;
            const id = Number(box.dataset.songModerationSelect);
            if (box.checked) moderationState.selected.add(id);
            else moderationState.selected.delete(id);
        });
        updateBulkState();
    });
    $("#song-moderation-bulk-apply").addEventListener("click", async () => {
        const action = $("#song-moderation-bulk-action").value;
        if (!moderationState.selected.size) return;
        if (action === "DELETE" && !window.confirm(`Delete ${moderationState.selected.size} selected songs?\n确定删除选中的 ${moderationState.selected.size} 首歌曲吗？`)) return;
        const button = $("#song-moderation-bulk-apply");
        button.disabled = true;
        try {
            const result = await api("/api/song-moderation/songs/bulk", {
                method: "POST",
                body: JSON.stringify({ action, ids: [...moderationState.selected] })
            });
            toast(`${result.updated} items updated / 已完成 ${result.updated} 项批量操作`);
            await loadSongModerationQueue();
        } catch (error) { handleError(error); } finally { button.disabled = false; }
    });

    window.openSongModerationDialog = openSongModerationDialog;
    window.loadSongModerationQueue = loadSongModerationQueue;
    window.updateSongModeratorAccess = updateSongModeratorAccess;
})();
