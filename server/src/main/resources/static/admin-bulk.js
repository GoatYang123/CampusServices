"use strict";

(() => {
    function setupBulk(config) {
        const tbody = document.querySelector(config.tbody);
        const selected = new Set();
        const table = tbody.closest("table");
        const headerRow = table.tHead.rows[0];
        const headerCell = document.createElement("th");
        headerCell.className = "bulk-select-col";
        const selectAll = document.createElement("input");
        selectAll.type = "checkbox";
        selectAll.className = "bulk-checkbox";
        selectAll.id = `${config.key}-select-all`;
        selectAll.setAttribute("aria-label", `Select all ${config.key} / 全选${config.zh}`);
        headerCell.append(selectAll);
        headerRow.prepend(headerCell);

        const bar = document.createElement("div");
        bar.className = "bulk-toolbar";
        const count = document.createElement("strong");
        count.id = `${config.key}-selected-count`;
        const action = document.createElement("select");
        action.id = `${config.key}-bulk-action`;
        action.setAttribute("aria-label", `Bulk action / ${config.zh}批量操作`);
        config.actions.forEach(([value, label]) => action.add(new Option(label, value)));
        const apply = document.createElement("button");
        apply.type = "button";
        apply.className = "secondary-button";
        apply.id = `${config.key}-bulk-apply`;
        apply.textContent = `Apply / ${config.zh}批量执行`;
        const hint = document.createElement("span");
        hint.className = "bulk-toolbar-hint";
        hint.textContent = "Select rows to act at once / 勾选后统一操作";
        bar.append(count, action, apply, hint);
        document.querySelector(config.anchor).after(bar);

        function visibleCheckboxes() {
            return [...tbody.querySelectorAll("tr")].map((row) => {
                const id = row.dataset[config.dataset];
                if (!id) return null;
                let cell = row.querySelector(".bulk-select-col");
                if (!cell) {
                    cell = document.createElement("td");
                    cell.className = "bulk-select-col";
                    const checkbox = document.createElement("input");
                    checkbox.type = "checkbox";
                    checkbox.className = "bulk-checkbox";
                    checkbox.dataset.value = id;
                    checkbox.setAttribute("aria-label", `Select ${id} / 选择 ${id}`);
                    checkbox.addEventListener("change", () => {
                        if (checkbox.checked) selected.add(id);
                        else selected.delete(id);
                        update();
                    });
                    cell.append(checkbox);
                    row.prepend(cell);
                }
                return cell.querySelector("input");
            }).filter(Boolean);
        }

        function update() {
            count.textContent = `${selected.size} selected / 已选 ${selected.size} 项`;
            apply.disabled = selected.size === 0;
            const boxes = visibleCheckboxes();
            selectAll.checked = boxes.length > 0 && boxes.every((box) => box.checked);
            selectAll.indeterminate = !selectAll.checked && boxes.some((box) => box.checked);
        }

        selectAll.addEventListener("change", () => {
            visibleCheckboxes().forEach((box) => {
                box.checked = selectAll.checked;
                const id = box.dataset.value;
                if (selectAll.checked) selected.add(id);
                else selected.delete(id);
            });
            update();
        });

        apply.addEventListener("click", async () => {
            if (!selected.size) return;
            const operation = action.value;
            if (operation === "DELETE" && !window.confirm(`Delete ${selected.size} selected items?\n确定删除选中的 ${selected.size} 项吗？`)) return;
            apply.disabled = true;
            try {
                const result = await api(config.endpoint, {
                    method: "POST",
                    body: JSON.stringify({ action: operation, [config.payload]: [...selected] })
                });
                selected.clear();
                toast(`${result.updated} items updated / 已完成 ${result.updated} 项批量操作`);
                await Promise.all(config.reload.map((name) => window[name]()));
            } catch (error) {
                handleError(error);
            } finally {
                update();
            }
        });

        new MutationObserver((records) => {
            if (!records.some((record) => record.target === tbody)) return;
            selected.clear();
            visibleCheckboxes();
            update();
        }).observe(tbody, { childList: true });
        visibleCheckboxes();
        update();
    }

    setupBulk({
        key: "songs", zh: "歌曲", tbody: "#admin-song-list", anchor: ".admin-toolbar",
        dataset: "songId", payload: "ids", endpoint: "/api/admin/songs/bulk",
        actions: [["APPROVE", "Approve / 批量通过"], ["REJECT", "Reject / 批量拒绝"], ["DELETE", "Delete / 批量删除"]],
        reload: ["loadSongs", "loadSummary"]
    });
    setupBulk({
        key: "students", zh: "学生", tbody: "#admin-student-list", anchor: ".roster-toolbar",
        dataset: "studentName", payload: "names", endpoint: "/api/admin/students/bulk",
        actions: [
            ["FORUM_GRANT", "Grant forum moderator / 授予论坛审核权限"],
            ["FORUM_REVOKE", "Revoke forum moderator / 收回论坛审核权限"],
            ["VIDEO_GRANT", "Allow video upload / 授予视频发布权限"],
            ["VIDEO_REVOKE", "Revoke video upload / 收回视频发布权限"],
            ["DELETE", "Delete students / 批量删除学生"]
        ],
        reload: ["loadStudents", "loadSummary"]
    });
})();
