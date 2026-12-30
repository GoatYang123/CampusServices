"use strict";

// 后台每周菜单表格与快捷评价词维护；菜单录入不调用 AI。
(() => {
    const $cafeteria = (selector) => document.querySelector(selector);
    const adminCafeteriaState = { week: null, originalCounts: new Map(), dirty: false, loading: false, phrases: [] };
    const today = () => new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 10);
    const weekdays = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"];
    const meals = [["BREAKFAST", "早餐"], ["LUNCH", "午餐"], ["DINNER", "晚餐"]];

    function shiftDate(value, days) {
        const date = new Date(`${value}T00:00:00Z`);
        date.setUTCDate(date.getUTCDate() + days);
        return date.toISOString().slice(0, 10);
    }

    function markDirty() {
        adminCafeteriaState.dirty = true;
        $cafeteria("#admin-cafeteria-week-message").textContent = "有尚未保存的修改。";
    }

    function dayRows(menuDate) {
        return [...document.querySelectorAll(`.admin-cafeteria-dish-row[data-menu-date="${menuDate}"]`)];
    }

    function updateDayRowspan(menuDate) {
        const header = document.querySelector(`[data-day-header="${menuDate}"]`);
        if (header) header.rowSpan = dayRows(menuDate).length + 6;
    }

    function createDishRow(menuDate, meal, name, includeHeader, dayIndex) {
        const row = document.createElement("tr");
        row.className = "admin-cafeteria-dish-row";
        row.dataset.menuDate = menuDate;
        row.dataset.meal = meal;
        if (includeHeader) {
            row.classList.add("admin-cafeteria-day-start");
            const header = document.createElement("th");
            header.scope = "rowgroup";
            header.dataset.dayHeader = menuDate;
            const weekday = document.createElement("strong");
            weekday.textContent = weekdays[dayIndex];
            const date = document.createElement("time");
            date.dateTime = menuDate;
            date.textContent = menuDate;
            header.append(weekday, date);
            row.append(header);
        }
        const inputCell = document.createElement("td");
        const input = document.createElement("input");
        input.type = "text";
        input.className = "admin-cafeteria-dish-input";
        input.dataset.menuDate = menuDate;
        input.dataset.meal = meal;
        input.maxLength = 120;
        input.value = name;
        input.placeholder = "输入菜品名称";
        input.setAttribute("aria-label", `${menuDate} ${meal} 菜品名称`);
        input.addEventListener("input", markDirty);
        inputCell.append(input);
        const actionCell = document.createElement("td");
        actionCell.className = "admin-cafeteria-dish-action";
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "table-button danger";
        remove.textContent = "删除";
        remove.setAttribute("aria-label", `删除 ${menuDate} 的这道菜`);
        remove.addEventListener("click", () => {
            const rows = dayRows(menuDate);
            if (rows.length === 1) {
                input.value = "";
            } else {
                row.remove();
                updateDayRowspan(menuDate);
            }
            markDirty();
        });
        actionCell.append(remove);
        row.append(inputCell, actionCell);
        return row;
    }

    function createMealHeading(label) {
        const row = document.createElement("tr");
        row.className = "admin-cafeteria-meal-heading";
        const cell = document.createElement("td");
        cell.colSpan = 2;
        const heading = document.createElement("strong");
        heading.textContent = label;
        cell.append(heading);
        row.append(cell);
        return row;
    }

    function createAddRow(menuDate, meal, dayIndex, mealLabel) {
        const row = document.createElement("tr");
        row.className = "admin-cafeteria-add-row";
        row.dataset.addRow = `${menuDate}:${meal}`;
        const cell = document.createElement("td");
        cell.colSpan = 2;
        const add = document.createElement("button");
        add.type = "button";
        add.className = "secondary-button";
        add.textContent = `+ 添加${mealLabel}菜品`;
        add.setAttribute("aria-label", `为${weekdays[dayIndex]}${mealLabel}添加菜品`);
        add.addEventListener("click", () => {
            const dishRow = createDishRow(menuDate, meal, "", false, dayIndex);
            row.before(dishRow);
            updateDayRowspan(menuDate);
            dishRow.querySelector("input").focus();
            markDirty();
        });
        cell.append(add);
        row.append(cell);
        return row;
    }

    function renderAdminWeek() {
        const week = adminCafeteriaState.week;
        if (!week) return;
        $cafeteria("#admin-cafeteria-week-start").value = week.weekStart;
        $cafeteria("#admin-cafeteria-week-range").textContent = `${week.weekStart} 至 ${week.weekEnd} · 周一至周日`;
        const body = $cafeteria("#admin-cafeteria-week-body");
        body.replaceChildren();
        adminCafeteriaState.originalCounts = new Map();
        week.days.forEach((day, dayIndex) => {
            adminCafeteriaState.originalCounts.set(day.menuDate, day.dishes.length);
            meals.forEach(([meal, mealLabel], mealIndex) => {
                body.append(createMealHeading(mealLabel));
                const mealDishes = day.dishes.filter((dish) => dish.meal === meal);
                const names = mealDishes.length ? mealDishes.map((dish) => dish.name) : [""];
                names.forEach((name, index) => body.append(createDishRow(day.menuDate, meal, name,
                    mealIndex === 0 && index === 0, dayIndex)));
                body.append(createAddRow(day.menuDate, meal, dayIndex, mealLabel));
            });
            updateDayRowspan(day.menuDate);
        });
        adminCafeteriaState.dirty = false;
    }

    async function loadAdminWeek(date) {
        if (adminCafeteriaState.loading) return;
        adminCafeteriaState.loading = true;
        const message = $cafeteria("#admin-cafeteria-week-message");
        message.textContent = "正在读取每周菜单……";
        try {
            const selected = date || $cafeteria("#admin-cafeteria-week-start").value || today();
            adminCafeteriaState.week = await api(`/api/admin/cafeteria/week?date=${encodeURIComponent(selected)}`);
            renderAdminWeek();
            message.textContent = "已读取整周菜单，可直接在表格中编辑。";
        } catch (error) {
            message.textContent = error.message;
            handleError(error);
        } finally {
            adminCafeteriaState.loading = false;
        }
    }

    function requestWeek(date) {
        if (adminCafeteriaState.dirty && !window.confirm("本周有尚未保存的修改，切换周次会丢失这些修改。确定继续吗？")) {
            if (adminCafeteriaState.week) $cafeteria("#admin-cafeteria-week-start").value = adminCafeteriaState.week.weekStart;
            return;
        }
        loadAdminWeek(date);
    }

    function collectMealNames(menuDate, meal) {
        return [...document.querySelectorAll(`.admin-cafeteria-dish-input[data-menu-date="${menuDate}"][data-meal="${meal}"]`)]
            .map((input) => input.value.trim()).filter(Boolean);
    }

    function collectWeekDays() {
        return adminCafeteriaState.week.days.map((day) => ({
            menuDate: day.menuDate,
            breakfast: collectMealNames(day.menuDate, "BREAKFAST"),
            lunch: collectMealNames(day.menuDate, "LUNCH"),
            dinner: collectMealNames(day.menuDate, "DINNER")
        }));
    }

    async function loadAdminPhrases() {
        try {
            adminCafeteriaState.phrases = await api("/api/admin/cafeteria/phrases");
            renderAdminPhrases();
        } catch (error) {
            handleError(error);
        }
    }

    function renderAdminPhrases() {
        const list = $cafeteria("#admin-cafeteria-phrase-list");
        list.replaceChildren();
        if (!adminCafeteriaState.phrases.length) {
            const empty = document.createElement("p");
            empty.className = "muted";
            empty.textContent = "暂无快捷评价词，可从 UTF-8 TXT 导入。";
            list.append(empty);
            return;
        }
        adminCafeteriaState.phrases.forEach((phrase) => {
            const row = document.createElement("div");
            row.className = "admin-cafeteria-phrase-row";
            const content = document.createElement("strong");
            content.textContent = phrase.content;
            const remove = document.createElement("button");
            remove.type = "button";
            remove.className = "table-button danger";
            remove.textContent = "停用";
            remove.addEventListener("click", async () => {
                if (!window.confirm(`确定停用“${phrase.content}”吗？历史评价不会删除。`)) return;
                remove.disabled = true;
                try {
                    await api(`/api/admin/cafeteria/phrases/${phrase.id}`, { method: "DELETE" });
                    toast("快捷评价词已停用");
                    await loadAdminPhrases();
                } catch (error) {
                    handleError(error);
                    remove.disabled = false;
                }
            });
            row.append(content, remove);
            list.append(row);
        });
    }

    $cafeteria("#admin-cafeteria-week-form").addEventListener("submit", async (event) => {
        event.preventDefault();
        if (!adminCafeteriaState.week || adminCafeteriaState.loading) return;
        const days = collectWeekDays();
        const removed = days.reduce((sum, day) => sum + Math.max(0,
            (adminCafeteriaState.originalCounts.get(day.menuDate) || 0)
            - day.breakfast.length - day.lunch.length - day.dinner.length), 0);
        if (removed > 0 && !window.confirm(`本次保存将减少 ${removed} 个菜品条目，被移除菜品的图片和评价也会一并删除。确定继续吗？`)) return;
        const form = event.currentTarget;
        const button = form.querySelector("button[type=submit]");
        const message = $cafeteria("#admin-cafeteria-week-message");
        button.disabled = true;
        message.textContent = "正在保存整周菜单……";
        try {
            adminCafeteriaState.week = await api("/api/admin/cafeteria/week", {
                method: "PUT",
                body: JSON.stringify({ weekStart: adminCafeteriaState.week.weekStart, days })
            });
            renderAdminWeek();
            message.textContent = "整周菜单已保存。";
            toast("每周菜单已发布");
        } catch (error) {
            message.textContent = error.message;
            handleError(error);
        } finally {
            button.disabled = false;
        }
    });

    $cafeteria("#admin-cafeteria-week-start").addEventListener("change", (event) => requestWeek(event.currentTarget.value));
    $cafeteria("#admin-cafeteria-previous-week").addEventListener("click", () => {
        const start = adminCafeteriaState.week?.weekStart || $cafeteria("#admin-cafeteria-week-start").value || today();
        requestWeek(shiftDate(start, -7));
    });
    $cafeteria("#admin-cafeteria-next-week").addEventListener("click", () => {
        const start = adminCafeteriaState.week?.weekStart || $cafeteria("#admin-cafeteria-week-start").value || today();
        requestWeek(shiftDate(start, 7));
    });

    $cafeteria("#admin-cafeteria-phrase-form").addEventListener("submit", async (event) => {
        event.preventDefault();
        const form = event.currentTarget;
        const button = form.querySelector("button[type=submit]");
        const message = $cafeteria("#admin-cafeteria-phrase-message");
        const file = $cafeteria("#admin-cafeteria-phrase-file").files[0];
        if (!file) {
            message.textContent = "请先选择 TXT 文件。";
            return;
        }
        button.disabled = true;
        message.textContent = "正在导入……";
        try {
            const body = new FormData();
            body.append("file", file);
            const result = await api("/api/admin/cafeteria/phrases/import", { method: "POST", body });
            adminCafeteriaState.phrases = result.phrases;
            renderAdminPhrases();
            message.textContent = `新增 ${result.addedCount} 条，跳过重复 ${result.duplicateCount} 条。`;
            form.reset();
            toast("快捷评价词导入完成");
        } catch (error) {
            message.textContent = error.message;
            handleError(error);
        } finally {
            button.disabled = false;
        }
    });

    $cafeteria("#admin-cafeteria-week-start").value = today();
    window.loadCafeteriaAdmin = () => Promise.all([loadAdminWeek(), loadAdminPhrases()]);
})();
