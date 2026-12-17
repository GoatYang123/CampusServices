"use strict";

const state = { csrf: "", user: null, settings: null, activePanel: "request", activeService: "forum", forumLoaded: false };
const UPDATE_STORAGE_KEY = "hbic-campus-services:seen-updates";
let sessionMonitor = null;
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

async function api(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = { "Accept": "application/json", ...(options.headers || {}) };
    if (options.body) headers["Content-Type"] = "application/json";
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

function toast(message, isError = false) {
    const element = $("#toast");
    element.textContent = message;
    element.classList.toggle("error", isError);
    element.classList.add("show");
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => element.classList.remove("show"), 3600);
}

function switchAuthPanel(panel) {
    const registering = panel === "register";
    $("#login-panel").classList.toggle("hidden", registering);
    $("#register-panel").classList.toggle("hidden", !registering);
    $("#login-tab").classList.toggle("active", !registering);
    $("#register-tab").classList.toggle("active", registering);
    $("#login-tab").setAttribute("aria-selected", String(!registering));
    $("#register-tab").setAttribute("aria-selected", String(registering));
    $("#login-error").textContent = "";
    $("#register-error").textContent = "";
    updateRegistrationState();
    prepareTurnstile(registering ? "register" : "login");
    if (!registering || state.settings?.registrationOpen !== false) {
        requestAnimationFrame(() => $(registering ? "#register-name" : "#student-name").focus({ preventScroll: true }));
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
}

async function prepareTurnstile(panel) {
    if (!state.settings?.turnstileEnabled) return;
    const action = panel === "register" ? "student-register" : "student-login";
    const errorElement = $(panel === "register" ? "#register-error" : "#login-error");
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

function showLogin(message = "") {
    clearInterval(sessionMonitor);
    sessionMonitor = null;
    $("#app-view").classList.add("hidden");
    $("#login-view").classList.remove("hidden");
    switchAuthPanel("login");
    $("#login-error").textContent = message;
    state.user = null;
    state.forumLoaded = false;
    updateModeratorAccess();
    $$(".service-nav-button").forEach((button) => button.classList.add("hidden"));
}

async function showApp(session) {
    state.user = session;
    updateModeratorAccess();
    $("#current-user").textContent = session.name;
    const initial = [...session.name][0] || "S";
    $("#user-avatar").textContent = initial;
    $("#post-avatar").textContent = initial;
    $("#login-view").classList.add("hidden");
    $("#app-view").classList.remove("hidden");
    $$(".service-nav-button").forEach((button) => button.classList.remove("hidden"));
    updateRequestState();
    await Promise.all([loadSettings(), loadForum()]);
    const requestedView = new URLSearchParams(window.location.search).get("view");
    switchService(requestedView === "melody" ? "melody" : "forum");
    startSessionMonitor();
}

function switchService(service) {
    const forum = service !== "melody";
    state.activeService = forum ? "forum" : "melody";
    $("#forum-view").classList.toggle("hidden", !forum);
    $("#melody-view").classList.toggle("hidden", forum);
    $("#forum-nav").classList.toggle("active", forum);
    $("#melody-nav").classList.toggle("active", !forum);
    if (forum) {
        $("#forum-nav").setAttribute("aria-current", "page");
        $("#melody-nav").removeAttribute("aria-current");
    } else {
        $("#melody-nav").setAttribute("aria-current", "page");
        $("#forum-nav").removeAttribute("aria-current");
    }
    $("#service-eyebrow").textContent = forum ? "HBIC FORUM · HBIC论坛" : "HBIC CAMPUS SERVICES · HBIC校园服务";
    $("#service-title").textContent = forum ? "Every voice, connected." : "Your campus, connected.";
    $("#service-description").textContent = forum
        ? "分享校园里的此刻，听见彼此的声音。"
        : (state.settings?.siteDescription || "校园服务，一站可达。");
    if (forum) {
        if (!state.forumLoaded) loadForum();
    } else {
        Promise.all([loadSettings(), loadSongs("pending"), loadSongs("played")]).catch(handleError);
    }
}

function startSessionMonitor() {
    clearInterval(sessionMonitor);
    sessionMonitor = setInterval(async () => {
        const currentName = state.user?.name;
        if (!currentName) return;
        try {
            const session = await api("/api/auth/session");
            if (session.role !== "student" || session.name !== currentName) {
                state.csrf = "";
                showLogin("This account signed in on another device. You have been signed out. / 该账号已在其他设备登录，你已掉线");
            } else {
                const permissionChanged = Boolean(state.user?.forumModerator) !== Boolean(session.forumModerator);
                state.user.forumModerator = Boolean(session.forumModerator);
                updateModeratorAccess();
                if (permissionChanged) await loadForum();
            }
        } catch (error) {
            // 网络暂时不可用时保留当前页面，下次继续检查。
        }
    }, 10000);
}

function updateRequestState() {
    const submitted = Boolean(state.user?.hasSubmitted);
    const open = state.settings?.requestsOpen !== false;
    $("#song-form").classList.toggle("hidden", submitted);
    $("#submitted-state").classList.toggle("hidden", !submitted);
    const status = $("#request-status");
    status.textContent = open ? "Open / 开放中" : "Closed / 暂未开放";
    status.classList.toggle("closed", !open);
    $("#submit-song").disabled = !open || submitted;
    $("#song-name").disabled = !open || submitted;
    $("#artist").disabled = !open || submitted;
    $("#message").disabled = !open || submitted;
}

function applySiteIdentity(settings) {
    const siteName = settings.siteName?.trim() || "HBIC校园服务";
    const siteDescription = settings.siteDescription?.trim() || "Campus services, all in one place. / 校园服务，一站可达。";
    $$('[data-site-name]').forEach((element) => element.textContent = siteName);
    $$('[data-site-description]').forEach((element) => element.textContent = siteDescription);
    document.title = `${siteName} · HBIC Campus Services`;
    $(".brand").setAttribute("aria-label", `${siteName}首页 / HBIC Campus Services home`);
    $('meta[name="description"]').setAttribute("content", siteDescription.replace(/\s+/g, " "));
    CampusTurnstile.configure(settings);
    prepareTurnstile("login");
}

async function loadSettings() {
    const settings = await api("/api/settings/public");
    state.settings = settings;
    applySiteIdentity(settings);
    $("#announcement-text").textContent = settings.announcement;
    $("#rules-content").textContent = settings.rules;
    $("#pending-count").textContent = settings.pendingCount;
    $("#played-count").textContent = settings.playedCount;
    $("#tab-pending-count").textContent = settings.pendingCount;
    updateRequestState();
    updateRegistrationState();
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
    return state.settings?.siteVersion || "1.3.1.1217";
}

function markCurrentUpdateSeen() {
    try {
        const versions = [...new Set([...readSeenUpdates(), currentSiteVersion()])];
        localStorage.setItem(UPDATE_STORAGE_KEY, JSON.stringify(versions));
    } catch {
        // 浏览器禁用存储时仍允许查看更新日志。
    }
}

function openUpdateDialog() {
    $("#update-version").textContent = currentSiteVersion();
    if (!$("#updates-dialog").open) $("#updates-dialog").showModal();
}

function maybeShowUpdateDialog() {
    if (!readSeenUpdates().includes(currentSiteVersion())) openUpdateDialog();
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

function emptySongs(played) {
    const container = document.createElement("div");
    container.className = "empty-state";
    container.append(svgIcon(played ? "m5 12 4 4L19 6" : "M9 18V5l11-2v13M9 8l11-2M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0Zm11-2a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z", "empty-icon"));
    const title = document.createElement("strong");
    title.textContent = played ? "No broadcast history yet / 还没有播放历史" : "Up Next is empty / 待播清单暂时为空";
    const text = document.createElement("span");
    text.textContent = played ? "Played songs will appear here. / 歌曲播放后，会在这里留下记录。" : "Approved requests will appear here. / 审核通过的歌曲会出现在这里。";
    container.append(title, text);
    return container;
}

function songElement(song, played, index) {
    const article = document.createElement("article");
    article.className = `song-item${played ? " played" : ""}`;
    const rank = document.createElement("div");
    rank.className = "song-rank";
    if (played) rank.append(svgIcon("m5 12 4 4L19 6"));
    else rank.textContent = String(index + 1).padStart(2, "0");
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
    article.append(rank, main);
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
        article.append(vote);
    } else {
        const votes = document.createElement("span");
        votes.className = "song-meta";
        votes.textContent = `${song.votes} votes / 票`;
        article.append(votes);
    }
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
    if (panel === "pending" || panel === "played") {
        loadSongs(panel);
        loadSettings().catch(handleError);
    }
}

function forumAction(kind, label, count) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = "forum-action";
    button.title = label;
    button.setAttribute("aria-label", label);
    const paths = {
        comment: "M21 11.5a8.4 8.4 0 0 1-9 8.4 9.5 9.5 0 0 1-4-.9L3 21l1.8-4.4A8.4 8.4 0 1 1 21 11.5Z",
        like: "M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z",
        repost: "m17 1 4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 23l-4-4 4-4m14-2v2a4 4 0 0 1-4 4H3"
    };
    const number = document.createElement("span");
    number.className = "forum-action-count";
    number.textContent = count;
    button.append(svgIcon(paths[kind]), number);
    return button;
}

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

function forumPostElement(post) {
    const article = document.createElement("article");
    article.className = "card forum-post";
    article.dataset.postId = post.id;

    const header = document.createElement("header");
    header.className = "forum-post-header";
    const avatar = document.createElement("span");
    avatar.className = "avatar";
    avatar.textContent = [...post.authorName][0] || "S";
    const authorBlock = document.createElement("div");
    authorBlock.className = "forum-post-author";
    const author = document.createElement("strong");
    author.textContent = post.authorName;
    const time = document.createElement("time");
    time.dateTime = post.createdAt;
    time.textContent = formatTime(post.createdAt);
    authorBlock.append(author, time);
    header.append(avatar, authorBlock);
    article.append(header);

    if (post.content) {
        const content = document.createElement("p");
        content.className = "forum-post-content";
        content.textContent = post.content;
        article.append(content);
    }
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
        article.append(label, original);
    }

    const actions = document.createElement("div");
    actions.className = "forum-post-actions";
    const commentButton = forumAction("comment", "Comments / 评论", post.comments);
    commentButton.setAttribute("aria-expanded", "false");
    const likeButton = forumAction("like", post.likedByMe ? "Unlike / 取消点赞" : "Like / 点赞", post.likes);
    likeButton.classList.toggle("liked", post.likedByMe);
    likeButton.setAttribute("aria-pressed", String(post.likedByMe));
    const repostButton = forumAction("repost", "Repost / 转发", post.reposts);
    repostButton.setAttribute("aria-expanded", "false");
    actions.append(commentButton, likeButton, repostButton);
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
        actions.append(deleteButton);
    }
    article.append(actions);

    const commentPanel = document.createElement("div");
    commentPanel.className = "forum-interaction-panel hidden";
    const commentList = document.createElement("div");
    commentList.className = "forum-comment-list";
    const emptyComments = document.createElement("p");
    emptyComments.className = "forum-empty-comments";
    const commentForm = document.createElement("form");
    commentForm.className = "forum-inline-form";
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
    commentPanel.append(commentList, emptyComments, commentForm, commentError);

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
            commentButton.querySelector(".forum-action-count").textContent = post.comments;
            toast("Comment posted / 评论已发布");
        } catch (error) {
            commentError.textContent = error.message;
            if (error.status === 401) handleError(error);
        } finally {
            commentSubmit.disabled = false;
        }
    });

    likeButton.addEventListener("click", async () => {
        likeButton.disabled = true;
        try {
            const result = await api(`/api/forum/posts/${post.id}/like`, { method: "POST" });
            post.likes = result.likes;
            post.likedByMe = result.liked;
            likeButton.querySelector(".forum-action-count").textContent = result.likes;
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
                toast("AI approved. Reposted to HBIC Forum / AI 审核通过，已转发到 HBIC 论坛");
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

async function loadForum() {
    if (!state.user) return;
    const feed = $("#forum-feed");
    feed.setAttribute("aria-busy", "true");
    try {
        const posts = await api("/api/forum/posts");
        feed.replaceChildren();
        if (!posts.length) feed.append(emptyForum());
        else posts.forEach((post) => feed.append(forumPostElement(post)));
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

$("#login-tab").addEventListener("click", () => switchAuthPanel("login"));
$("#register-tab").addEventListener("click", () => switchAuthPanel("register"));
const localToday = new Date();
localToday.setMinutes(localToday.getMinutes() - localToday.getTimezoneOffset());
$("#register-birth-date").max = localToday.toISOString().slice(0, 10);

$("#login-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = event.currentTarget.querySelector("button[type=submit]");
    button.disabled = true;
    $("#login-error").textContent = "";
    try {
        const turnstileToken = await requireTurnstile("login");
        const session = await api("/api/auth/student/login", {
            method: "POST",
            body: JSON.stringify({ name: $("#student-name").value.trim(), turnstileToken })
        });
        state.csrf = session.csrfToken;
        await showApp(session);
    } catch (error) {
        $("#login-error").textContent = error.message;
    } finally {
        resetTurnstile("login");
        button.disabled = false;
    }
});

$("#register-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector("button[type=submit]");
    button.disabled = true;
    $("#register-error").textContent = "";
    try {
        const turnstileToken = await requireTurnstile("register");
        const session = await api("/api/auth/student/register", {
            method: "POST",
            body: JSON.stringify({
                name: $("#register-name").value.trim(),
                birthDate: $("#register-birth-date").value,
                turnstileToken
            })
        });
        state.csrf = session.csrfToken;
        form.reset();
        await showApp(session);
        toast("Registration complete. Welcome! / 注册成功，欢迎加入");
    } catch (error) {
        if (error.status === 403) {
            state.settings = { ...state.settings, registrationOpen: false };
            updateRegistrationState();
        }
        $("#register-error").textContent = error.message;
    } finally {
        resetTurnstile("register");
        button.disabled = state.settings?.registrationOpen === false;
    }
});

$("#logout-button").addEventListener("click", async () => {
    try {
        await api("/api/auth/logout", { method: "POST" });
        state.csrf = "";
        $("#login-form").reset();
        showLogin();
        $("#student-name").focus();
    } catch (error) {
        handleError(error);
    }
});

$("#forum-nav").addEventListener("click", () => switchService("forum"));
$("#melody-nav").addEventListener("click", () => switchService("melody"));
$("#forum-melody-link").addEventListener("click", () => switchService("melody"));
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
    const button = $("#submit-post");
    button.disabled = true;
    $("#post-error").textContent = "";
    try {
        const post = await api("/api/forum/posts", {
            method: "POST", body: JSON.stringify({ content: $("#post-content").value.trim() })
        });
        form.reset();
        $("#post-length").textContent = "0";
        await loadForum();
        if (post.moderationStatus === "APPROVED") {
            toast("AI approved. Posted to HBIC Forum / AI 审核通过，帖子已发布");
        } else if (post.moderationStatus === "REJECTED") {
            toast(`Not published: ${post.moderationReason} / 帖子未发布`, true);
        } else {
            toast("Sent to student moderators. It will publish after approval. / 已转学生审核员，审核通过后发布");
        }
    } catch (error) {
        $("#post-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        button.disabled = false;
    }
});

$("#song-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const button = $("#submit-song");
    button.disabled = true;
    $("#song-error").textContent = "";
    try {
        const result = await api("/api/songs", {
            method: "POST",
            body: JSON.stringify({
                songName: $("#song-name").value.trim(),
                artist: $("#artist").value.trim(),
                message: $("#message").value.trim()
            })
        });
        state.user.hasSubmitted = true;
        form.reset();
        $("#message-length").textContent = "0";
        updateRequestState();
        await Promise.all([loadSettings(), loadSongs("pending")]);
        toast(result.message || "Request submitted. Awaiting admin approval. / 点歌已提交，等待管理员审核");
    } catch (error) {
        if (error.status === 409) {
            state.user.hasSubmitted = true;
            updateRequestState();
        }
        $("#song-error").textContent = error.message;
        if (error.status === 401) handleError(error);
    } finally {
        button.disabled = state.settings?.requestsOpen === false || state.user?.hasSubmitted;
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
$("#close-rules").addEventListener("click", () => $("#rules-dialog").close());
$("#rules-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#updates-button").addEventListener("click", openUpdateDialog);
$("#close-updates").addEventListener("click", closeUpdateDialog);
$("#updates-dialog").addEventListener("close", markCurrentUpdateSeen);
$("#updates-dialog").addEventListener("cancel", markCurrentUpdateSeen);
$("#updates-dialog").addEventListener("click", (event) => {
    if (event.target === event.currentTarget) closeUpdateDialog();
});

(async function initialize() {
    try {
        const settings = await api("/api/settings/public");
        state.settings = settings;
        applySiteIdentity(settings);
        $("#rules-content").textContent = settings.rules;
        const session = await api("/api/auth/session");
        state.csrf = session.csrfToken;
        if (session.role === "student") await showApp(session);
        else showLogin();
        const view = new URLSearchParams(window.location.search).get("view");
        if (view === "guidelines") {
            $("#rules-dialog").showModal();
        } else if (view === "updates") {
            openUpdateDialog();
        } else if (!$("#login-view").classList.contains("hidden")) {
            maybeShowUpdateDialog();
        }
    } catch (error) {
        showLogin("Unable to connect. Please refresh and try again. / 系统暂时无法连接，请稍后刷新重试");
        toast(error.message, true);
    }
})();
