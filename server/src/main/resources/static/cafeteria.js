"use strict";

// 食堂每日菜品：公开菜单与已通过内容，学生上传和评价，审核员处理待审内容。
window.CampusCafeteria = (() => {
    const local = { menu: null, week: null, selectedDate: null, phrases: [], activeDishId: null, requestSerial: 0, submitting: false };
    const $cafeteria = (selector) => document.querySelector(selector);
    const today = () => new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 10);
    const weekdays = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"];
    const meals = [["BREAKFAST", "早餐"], ["LUNCH", "午餐"], ["DINNER", "晚餐"]];

    function shiftDate(value, days) {
        const date = new Date(`${value}T00:00:00Z`);
        date.setUTCDate(date.getUTCDate() + days);
        return date.toISOString().slice(0, 10);
    }

    function formatTime(value) {
        if (!value) return "—";
        return new Intl.DateTimeFormat("zh-CN", { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit", hour12: false }).format(new Date(value));
    }

    function emptyMessage(text) {
        const empty = document.createElement("p");
        empty.className = "empty-state";
        empty.textContent = text;
        return empty;
    }

    async function loadPhrases() {
        local.phrases = await api("/api/cafeteria/phrases");
        renderPhrases();
    }

    async function loadMenu() {
        const serial = ++local.requestSerial;
        const requestedDate = local.selectedDate || $cafeteria("#cafeteria-date").value || today();
        const list = $cafeteria("#cafeteria-dish-list");
        list.setAttribute("aria-busy", "true");
        try {
            const week = await api(`/api/cafeteria/week?date=${encodeURIComponent(requestedDate)}`);
            if (serial !== local.requestSerial) return;
            local.week = week;
            const dates = week.days.map((day) => day.menuDate);
            if (!dates.includes(local.selectedDate)) {
                local.selectedDate = dates.includes(today()) ? today() : week.weekStart;
            }
            selectDay(local.selectedDate);
        } catch (error) {
            handleError(error);
        } finally {
            list.setAttribute("aria-busy", "false");
        }
    }

    function selectDay(menuDate) {
        if (!local.week) return;
        local.selectedDate = menuDate;
        local.menu = local.week.days.find((day) => day.menuDate === menuDate) || null;
        $cafeteria("#cafeteria-date").value = menuDate;
        renderWeekDays();
        renderMenu();
        if ($cafeteria("#cafeteria-dish-dialog").open) renderDishDetail();
    }

    function renderWeekDays() {
        const container = $cafeteria("#cafeteria-week-days");
        container.replaceChildren();
        local.week.days.forEach((day, index) => {
            const selected = day.menuDate === local.selectedDate;
            const button = document.createElement("button");
            button.type = "button";
            button.className = `cafeteria-week-day${selected ? " active" : ""}`;
            button.setAttribute("role", "tab");
            button.setAttribute("aria-selected", String(selected));
            button.setAttribute("aria-controls", "cafeteria-dish-list");
            button.tabIndex = selected ? 0 : -1;
            const weekday = document.createElement("strong");
            weekday.textContent = weekdays[index];
            const meta = document.createElement("small");
            meta.textContent = `${day.menuDate.slice(5).replace("-", "/")} · ${day.dishes.length} 道`;
            button.append(weekday, meta);
            button.addEventListener("click", () => selectDay(day.menuDate));
            button.addEventListener("keydown", (event) => {
                if (!["ArrowLeft", "ArrowRight"].includes(event.key)) return;
                event.preventDefault();
                const next = (index + (event.key === "ArrowRight" ? 1 : 6)) % 7;
                selectDay(local.week.days[next].menuDate);
                container.children[next].focus();
            });
            container.append(button);
        });
    }

    function renderMenu() {
        const list = $cafeteria("#cafeteria-dish-list");
        list.replaceChildren();
        const dishes = local.menu?.dishes || [];
        const weeklyDishes = local.week?.days.flatMap((day) => day.dishes) || [];
        const photoCount = weeklyDishes.reduce((sum, dish) => sum + Number(dish.photoCount || 0), 0);
        const commentCount = weeklyDishes.reduce((sum, dish) => sum + (dish.comments?.length || 0), 0);
        $cafeteria("#cafeteria-dish-count").textContent = String(weeklyDishes.length);
        $cafeteria("#cafeteria-photo-count").textContent = String(photoCount);
        $cafeteria("#cafeteria-comment-count").textContent = String(commentCount);
        $cafeteria("#cafeteria-menu-caption").textContent = local.week
            ? `${local.week.weekStart} 至 ${local.week.weekEnd} · 每周表格菜单，同学们分享真实菜品图片`
            : "选择周次查看菜单";
        if (!dishes.length) {
            list.append(emptyMessage(`${local.selectedDate} 没有菜品。可选择本周其他日期查看。 / No dishes are listed for this day.`));
            return;
        }
        meals.forEach(([meal, mealLabel]) => {
            const mealDishes = dishes.filter((dish) => (dish.meal || "LUNCH") === meal);
            if (!mealDishes.length) return;
            const section = document.createElement("section");
            section.className = "cafeteria-meal-section";
            const heading = document.createElement("div");
            heading.className = "cafeteria-meal-heading";
            const title = document.createElement("h3");
            title.textContent = mealLabel;
            const count = document.createElement("small");
            count.textContent = `${mealDishes.length} 道菜`;
            heading.append(title, count);
            const grid = document.createElement("div");
            grid.className = "cafeteria-dish-grid";
            mealDishes.forEach((dish) => grid.append(dishCard(dish)));
            section.append(heading, grid);
            list.append(section);
        });
    }

    function dishCard(dish) {
        const card = document.createElement("article");
        card.className = "card cafeteria-dish-card";
        const open = document.createElement("button");
        open.type = "button";
        open.className = "cafeteria-dish-open";
        open.setAttribute("aria-label", `查看${dish.name}的图片与评价 / View ${dish.name}`);
        const visual = document.createElement("span");
        visual.className = "cafeteria-dish-visual";
        if (dish.coverUrl) {
            const image = document.createElement("img");
            image.src = dish.coverUrl;
            image.alt = `${dish.name} · 学生上传菜品图`;
            image.loading = "lazy";
            visual.append(image);
        } else {
            const placeholder = document.createElement("span");
            placeholder.className = "cafeteria-photo-placeholder";
            placeholder.textContent = "等待第一张菜品照片";
            visual.append(placeholder);
        }
        const copy = document.createElement("span");
        copy.className = "cafeteria-dish-copy";
        const name = document.createElement("strong");
        name.textContent = dish.name;
        const meta = document.createElement("small");
        meta.textContent = `${dish.photoCount || 0} 张图片 · ${dish.comments?.length || 0} 条评价`;
        const action = document.createElement("span");
        action.className = "cafeteria-card-action";
        action.textContent = "查看图集与评价 →";
        copy.append(name, meta, action);
        open.append(visual, copy);
        open.addEventListener("click", () => openDish(dish.id));
        card.append(open);
        return card;
    }

    function openDish(dishId) {
        local.activeDishId = Number(dishId);
        renderDishDetail();
        const dialog = $cafeteria("#cafeteria-dish-dialog");
        if (!dialog.open) dialog.showModal();
    }

    function renderDishDetail() {
        const dish = local.menu?.dishes?.find((item) => item.id === local.activeDishId);
        if (!dish) {
            if ($cafeteria("#cafeteria-dish-dialog").open) $cafeteria("#cafeteria-dish-dialog").close();
            return;
        }
        $cafeteria("#cafeteria-dish-title").textContent = dish.name;
        $cafeteria("#cafeteria-dish-subtitle").textContent = `${local.menu.menuDate} · ${dish.photoCount || 0} 张图片 · ${dish.comments?.length || 0} 条评价`;
        const gallery = $cafeteria("#cafeteria-photo-gallery");
        gallery.replaceChildren();
        if (!dish.photos?.length) {
            gallery.append(emptyMessage("还没有公开的菜品照片，登录后可以上传第一张。"));
        } else {
            dish.photos.forEach((photo) => {
                const button = document.createElement("button");
                button.type = "button";
                button.className = "cafeteria-gallery-item";
                const image = document.createElement("img");
                image.src = photo.imageUrl;
                image.alt = `${dish.name} · ${photo.authorName} 上传`;
                image.loading = "lazy";
                const caption = document.createElement("span");
                caption.textContent = `${photo.authorName} · ${formatTime(photo.createdAt)}`;
                button.append(image, caption);
                button.addEventListener("click", () => {
                    const viewerImage = $cafeteria("#image-viewer-image");
                    viewerImage.src = photo.imageUrl;
                    viewerImage.alt = `${dish.name} · ${photo.authorName} 上传的菜品图`;
                    $cafeteria("#image-viewer-dialog").showModal();
                });
                gallery.append(button);
            });
        }
        const comments = $cafeteria("#cafeteria-comment-list");
        comments.replaceChildren();
        if (!dish.comments?.length) {
            comments.append(emptyMessage("还没有公开评价。评价经审核后显示，不支持回复。"));
        } else {
            dish.comments.forEach((comment) => {
                const item = document.createElement("article");
                item.className = "cafeteria-comment";
                const head = document.createElement("div");
                const author = document.createElement("strong");
                author.textContent = comment.authorName;
                const time = document.createElement("time");
                time.textContent = formatTime(comment.createdAt);
                head.append(author, time);
                const content = document.createElement("p");
                content.textContent = comment.content;
                item.append(head, content);
                comments.append(item);
            });
        }
        renderPhrases();
        updateAccess();
    }

    function renderPhrases() {
        const container = $cafeteria("#cafeteria-phrase-list");
        if (!container) return;
        container.replaceChildren();
        local.phrases.forEach((phrase) => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "cafeteria-phrase-button";
            button.textContent = phrase.content;
            button.disabled = !state.user || local.submitting;
            button.title = state.user ? `提交“${phrase.content}”评价` : "登录后评价";
            button.addEventListener("click", () => submitComment(phrase.content));
            container.append(button);
        });
    }

    async function submitComment(content) {
        if (!state.user) {
            openAuthDialog("登录后可以评价菜品。 / Sign in to comment.");
            return;
        }
        if (!local.activeDishId || local.submitting) return;
        const text = String(content || "").trim();
        if (!text) return;
        local.submitting = true;
        const button = $cafeteria("#cafeteria-comment-submit");
        button.disabled = true;
        renderPhrases();
        $cafeteria("#cafeteria-comment-message").textContent = "正在提交并进行 AI 审核……";
        try {
            const result = await api(`/api/cafeteria/dishes/${local.activeDishId}/comments`, {
                method: "POST", body: JSON.stringify({ content: text })
            });
            $cafeteria("#cafeteria-comment-form").reset();
            $cafeteria("#cafeteria-comment-message").textContent = result.message;
            toast(result.message);
            await loadMenu();
        } catch (error) {
            $cafeteria("#cafeteria-comment-message").textContent = error.message;
            handleError(error);
        } finally {
            local.submitting = false;
            button.disabled = !state.user;
            renderPhrases();
        }
    }

    async function uploadPhoto(event) {
        event.preventDefault();
        if (!state.user || !local.activeDishId || local.submitting) return;
        const form = event.currentTarget;
        const input = $cafeteria("#cafeteria-photo-input");
        const file = input.files[0];
        const message = $cafeteria("#cafeteria-photo-message");
        if (!file) {
            message.textContent = "请先选择菜品图片。";
            return;
        }
        if (file.size > 2 * 1024 * 1024) {
            message.textContent = "食堂图片不能超过 2M。";
            return;
        }
        local.submitting = true;
        const button = $cafeteria("#cafeteria-photo-submit");
        button.disabled = true;
        message.textContent = "正在上传并进行 AI 图片审核，请勿关闭页面……";
        try {
            const body = new FormData();
            body.append("image", file);
            const result = await api(`/api/cafeteria/dishes/${local.activeDishId}/photos`, { method: "POST", body });
            form.reset();
            message.textContent = result.message;
            toast(result.message);
            await loadMenu();
        } catch (error) {
            message.textContent = error.message;
            handleError(error);
        } finally {
            local.submitting = false;
            button.disabled = !state.user;
            renderPhrases();
        }
    }

    function updateAccess() {
        const signedIn = Boolean(state.user);
        $cafeteria("#cafeteria-guest-prompt")?.classList.toggle("hidden", signedIn);
        $cafeteria("#cafeteria-photo-form")?.classList.toggle("hidden", !signedIn);
        $cafeteria("#cafeteria-comment-form")?.classList.toggle("hidden", !signedIn);
        const moderator = Boolean(state.user?.forumModerator);
        $cafeteria("#cafeteria-moderation-link")?.classList.toggle("hidden", !moderator);
        if (!moderator && $cafeteria("#cafeteria-moderation-dialog")?.open) $cafeteria("#cafeteria-moderation-dialog").close();
        renderPhrases();
    }

    async function loadModerationQueue() {
        if (!state.user?.forumModerator) return;
        const list = $cafeteria("#cafeteria-moderation-list");
        list.setAttribute("aria-busy", "true");
        try {
            const items = await api("/api/cafeteria/moderation/queue");
            list.replaceChildren();
            $cafeteria("#cafeteria-moderation-count").textContent = String(items.length);
            if (!items.length) {
                list.append(emptyMessage("暂无待审核的菜品图片或评价。"));
                return;
            }
            items.forEach((item) => list.append(moderationCard(item)));
        } catch (error) {
            handleError(error);
        } finally {
            list.setAttribute("aria-busy", "false");
        }
    }

    function moderationCard(item) {
        const card = document.createElement("article");
        card.className = "cafeteria-moderation-item";
        const heading = document.createElement("div");
        heading.className = "cafeteria-moderation-heading";
        const title = document.createElement("strong");
        title.textContent = `${item.kind === "PHOTO" ? "菜品图片" : "菜品评价"} · ${item.dishName}`;
        const meta = document.createElement("span");
        meta.textContent = `${item.menuDate} · ${item.authorName} · ${formatTime(item.createdAt)}`;
        heading.append(title, meta);
        card.append(heading);
        if (item.imageUrl) {
            const image = document.createElement("img");
            image.className = "cafeteria-moderation-image";
            image.src = item.imageUrl;
            image.alt = `${item.dishName} 待审核图片`;
            card.append(image);
        }
        if (item.content) {
            const content = document.createElement("p");
            content.className = "cafeteria-moderation-content";
            content.textContent = item.content;
            card.append(content);
        }
        const reason = document.createElement("small");
        reason.textContent = item.moderationReason || "等待人工审核";
        card.append(reason);
        const actions = document.createElement("div");
        actions.className = "cafeteria-moderation-actions";
        [["APPROVED", "通过并公开", "approve"], ["REJECTED", "拒绝公开", "danger"]].forEach(([decision, label, className]) => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = `table-button ${className}`;
            button.textContent = label;
            button.addEventListener("click", async () => {
                actions.querySelectorAll("button").forEach((element) => { element.disabled = true; });
                try {
                    await api(`/api/cafeteria/moderation/${item.kind}/${item.id}`, {
                        method: "PATCH", body: JSON.stringify({ decision, reason: "" })
                    });
                    toast(decision === "APPROVED" ? "内容已通过并公开" : "内容已拒绝公开");
                    await Promise.all([loadModerationQueue(), loadMenu()]);
                } catch (error) {
                    handleError(error);
                    actions.querySelectorAll("button").forEach((element) => { element.disabled = false; });
                }
            });
            actions.append(button);
        });
        card.append(actions);
        return card;
    }

    async function activate() {
        if (!local.selectedDate) local.selectedDate = $cafeteria("#cafeteria-date").value || today();
        await Promise.all([loadMenu(), loadPhrases()]);
    }

    $cafeteria("#cafeteria-date").addEventListener("change", (event) => {
        local.selectedDate = event.currentTarget.value || today();
        loadMenu();
    });
    $cafeteria("#cafeteria-previous-week").addEventListener("click", () => {
        local.selectedDate = shiftDate(local.week?.weekStart || local.selectedDate || today(), -7);
        loadMenu();
    });
    $cafeteria("#cafeteria-next-week").addEventListener("click", () => {
        local.selectedDate = shiftDate(local.week?.weekStart || local.selectedDate || today(), 7);
        loadMenu();
    });
    $cafeteria("#cafeteria-refresh").addEventListener("click", activate);
    $cafeteria("#close-cafeteria-dish").addEventListener("click", () => $cafeteria("#cafeteria-dish-dialog").close());
    $cafeteria("#cafeteria-dish-dialog").addEventListener("click", (event) => {
        if (event.target === event.currentTarget) event.currentTarget.close();
    });
    $cafeteria("#cafeteria-photo-form").addEventListener("submit", uploadPhoto);
    $cafeteria("#cafeteria-comment-form").addEventListener("submit", (event) => {
        event.preventDefault();
        submitComment($cafeteria("#cafeteria-comment-input").value);
    });
    $cafeteria("#cafeteria-moderation-link").addEventListener("click", async () => {
        const dialog = $cafeteria("#cafeteria-moderation-dialog");
        if (!dialog.open) dialog.showModal();
        await loadModerationQueue();
    });
    $cafeteria("#refresh-cafeteria-moderation").addEventListener("click", loadModerationQueue);
    $cafeteria("#close-cafeteria-moderation").addEventListener("click", () => $cafeteria("#cafeteria-moderation-dialog").close());
    $cafeteria("#cafeteria-moderation-dialog").addEventListener("click", (event) => {
        if (event.target === event.currentTarget) event.currentTarget.close();
    });

    return { activate, updateAccess, loadMenu };
})();
