"use strict";

window.CampusGpa = (() => {
const list = document.querySelector("#assessment-list");
const form = document.querySelector("#gpa-form");
const addButton = document.querySelector("#add-assessment");
const errorBox = document.querySelector("#gpa-error");
const calculateButton = document.querySelector("#calculate-button");
const saveButton = document.querySelector("#save-grades-button");
const subjectInput = document.querySelector("#subject");
const targetInput = document.querySelector("#target");
const savedCourses = document.querySelector("#saved-courses");
const deleteCourseButton = document.querySelector("#delete-course-button");
const loginDialog = document.querySelector("#gpa-login-dialog");
const loginError = document.querySelector("#gpa-login-error");
const loginButton = document.querySelector("#gpa-open-login");
const accountError = document.querySelector("#gpa-account-error");
const saveStatus = document.querySelector("#save-status");
let csrfToken = "";
let studentName = "";
let formDirty = false;
let turnstileEnabled = false;
let draggedAssessment = null;

function applySlogans(settings = {}) {
    // GPA 使用独立欢迎区，必须同步主站内嵌页面与 gpa.html。
    const title = settings.gpaTitle?.trim();
    const subtitle = settings.gpaSubtitle?.trim();
    document.querySelector("#gpa-title").textContent = title && title !== "Every mark. Every weight." ? title : "GPA calculator";
    document.querySelector(".gpa-hero .hero-zh").textContent = subtitle && subtitle !== "每一项成绩，都有它自己的分量。" ? subtitle : "成绩计算器";
}

async function api(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = { Accept: "application/json", ...(options.headers || {}) };
    if (options.body) headers["Content-Type"] = "application/json";
    if (method !== "GET" && csrfToken) headers["X-CSRF-Token"] = csrfToken;
    const response = await fetch(path, { ...options, method, headers, credentials: "same-origin" });
    const body = await response.json().catch(() => null);
    if (!response.ok || !body?.success) {
        const error = new Error(body?.message || "Request failed. Please try again. / 请求失败，请稍后重试");
        error.status = response.status;
        throw error;
    }
    return body.data;
}

async function prepareGpaTurnstile() {
    if (!turnstileEnabled) return;
    try {
        await CampusTurnstile.render(
            "gpa-turnstile",
            "student-login",
            () => { loginError.textContent = ""; },
            (message) => { loginError.textContent = message; }
        );
    } catch {
        loginError.textContent = "Verification could not load. Please refresh and retry. / 验证加载失败，请刷新后重试";
    }
}

async function requireGpaTurnstile() {
    if (!turnstileEnabled) return "";
    await prepareGpaTurnstile();
    const token = CampusTurnstile.response("gpa-turnstile");
    if (!token) throw new Error("Please complete human verification. / 请先完成人机验证");
    return token;
}

function clearAssessmentDragIndicators() {
    list.querySelectorAll(".drag-over-top, .drag-over-bottom").forEach(row => {
        row.classList.remove("drag-over-top", "drag-over-bottom");
    });
}

function beginAssessmentDrag(row, handle, event) {
    if (event.button !== 0 || list.children.length < 2) return;
    event.preventDefault();
    handle.focus({ preventScroll: true });
    draggedAssessment = { row, handle, pointerId: event.pointerId, over: null, before: false };
    row.classList.add("dragging");
    handle.setAttribute("aria-grabbed", "true");
}

function updateAssessmentDrag(event) {
    if (!draggedAssessment || event.pointerId !== draggedAssessment.pointerId) return;
    event.preventDefault();
    clearAssessmentDragIndicators();
    const over = document.elementFromPoint(event.clientX, event.clientY)?.closest(".assessment-row");
    draggedAssessment.over = over || null;
    if (!over || over === draggedAssessment.row) return;
    const rect = over.getBoundingClientRect();
    draggedAssessment.before = event.clientY < rect.top + rect.height / 2;
    over.classList.add(draggedAssessment.before ? "drag-over-top" : "drag-over-bottom");
}

function finishAssessmentDrag(event, cancelled = false) {
    if (!draggedAssessment || event.pointerId !== draggedAssessment.pointerId) return;
    const { row, handle, over, before } = draggedAssessment;
    const moved = !cancelled && over && over !== row;
    if (moved) list.insertBefore(row, before ? over : over.nextSibling);
    row.classList.remove("dragging");
    handle.setAttribute("aria-grabbed", "false");
    draggedAssessment = null;
    clearAssessmentDragIndicators();
    if (moved) markDirty();
}

// 移动和释放监听放在文档层，指针离开手柄或当前行后仍能完成拖拽。
document.addEventListener("pointermove", updateAssessmentDrag);
document.addEventListener("pointerup", event => finishAssessmentDrag(event));
document.addEventListener("pointercancel", event => finishAssessmentDrag(event, true));

function initializeAssessmentDrag(row, handle) {
    handle.setAttribute("aria-grabbed", "false");
    handle.addEventListener("pointerdown", event => beginAssessmentDrag(row, handle, event));
    // 键盘也可调整顺序，焦点留在当前手柄上便于连续移动。
    handle.addEventListener("keydown", event => {
        if (!["ArrowUp", "ArrowDown"].includes(event.key)) return;
        event.preventDefault();
        const sibling = event.key === "ArrowUp" ? row.previousElementSibling : row.nextElementSibling;
        if (!sibling) return;
        if (event.key === "ArrowUp") list.insertBefore(row, sibling);
        else list.insertBefore(sibling, row);
        handle.focus({ preventScroll: true });
        markDirty();
    });
}

function addAssessment(data = {}) {
    if (list.children.length >= 100) return;
    const row = document.createElement("div");
    row.className = "assessment-row";
    row.innerHTML = `
        <input class="assessment-name" type="text" maxlength="80" aria-label="Assessment name / 项目名称" placeholder="Item name / 项目名称" required>
        <select class="assessment-category" aria-label="Category / 类别">
            <option value="QUIZ">Quiz / 测验</option>
            <option value="ASSIGNMENT">Assignment / 作业</option>
            <option value="PROJECT">Project / 项目</option>
            <option value="TEST">Test / 单元测试</option>
            <option value="FINAL_EXAM">Final Exam / 期末考试</option>
        </select>
        <input class="assessment-weight" type="number" min="0.01" max="100" step="0.01" aria-label="Weight percent / 权重百分比" placeholder="Weight" required>
        <input class="assessment-score" type="number" min="0" max="100" step="0.01" aria-label="Score percent; blank if upcoming / 分数，未考留空" placeholder="Upcoming">
        <button class="remove-assessment" type="button" aria-label="Remove assessment / 删除项目" title="Remove / 删除">×</button>`;
    const dragHandle = document.createElement("button");
    dragHandle.type = "button";
    dragHandle.className = "assessment-drag-handle";
    dragHandle.setAttribute("aria-label", "Drag to reorder or use arrow keys / 拖拽或用上下方向键排序");
    dragHandle.title = "Drag to reorder / 拖拽排序";
    dragHandle.innerHTML = '<svg viewBox="0 0 16 24" aria-hidden="true"><circle cx="5" cy="6" r="1.5"/><circle cx="5" cy="12" r="1.5"/><circle cx="5" cy="18" r="1.5"/><circle cx="11" cy="6" r="1.5"/><circle cx="11" cy="12" r="1.5"/><circle cx="11" cy="18" r="1.5"/></svg>';
    row.prepend(dragHandle);
    initializeAssessmentDrag(row, dragHandle);
    row.querySelector(".assessment-name").value = data.name ?? "";
    row.querySelector(".assessment-category").value = data.category || "QUIZ";
    row.querySelector(".assessment-weight").value = data.weight ?? "";
    row.querySelector(".assessment-score").value = data.score ?? "";
    row.querySelector(".remove-assessment").addEventListener("click", () => {
        if (list.children.length === 1) {
            showError("Keep at least one assessment. / 至少保留一个考核项目。");
            return;
        }
        row.remove();
        updateWeightStatus();
        updateRemoveButtons();
        markDirty();
    });
    row.addEventListener("input", () => {
        errorBox.textContent = "";
        updateWeightStatus();
        markDirty();
    });
    row.addEventListener("change", () => {
        updateWeightStatus();
        markDirty();
    });
    list.append(row);
    updateWeightStatus();
    updateRemoveButtons();
}

function updateRemoveButtons() {
    addButton.disabled = list.children.length >= 100;
}

function readNumber(input, label, allowBlank, allowZero) {
    const raw = input.value.trim();
    if (!raw) {
        if (allowBlank) return null;
        throw new Error(`${label} is required / 请填写${label}。`);
    }
    if (!/^\d+(\.\d{1,2})?$/.test(raw)) {
        throw new Error(`${label} must be a number with at most 2 decimals / ${label}须为最多两位小数的数字。`);
    }
    const value = Number(raw);
    const minimumValid = allowZero ? value >= 0 : value > 0;
    if (!Number.isFinite(value) || !minimumValid || value > 100) {
        throw new Error(`${label} must be ${allowZero ? "0–100" : "greater than 0 and at most 100"} / ${label}超出范围。`);
    }
    return value;
}

function collectRequest() {
    const subject = subjectInput.value.trim();
    if (!subject) throw new Error("Enter a subject name. / 请填写课程名称。");
    const target = readNumber(targetInput, "Target / 目标成绩", false, true);
    const names = new Set();
    let finalExams = 0;
    let total = 0;
    const assessments = [...list.children].map((row, index) => {
        const name = row.querySelector(".assessment-name").value.trim();
        if (!name) throw new Error(`Assessment ${index + 1}: enter a name / 请填写第 ${index + 1} 项名称。`);
        const normalized = name.toLocaleLowerCase();
        if (names.has(normalized)) throw new Error(`Duplicate assessment name: ${name} / 项目名称不能重复。`);
        names.add(normalized);
        const category = row.querySelector(".assessment-category").value;
        if (category === "FINAL_EXAM" && ++finalExams > 1) {
            throw new Error("Only one Final Exam is allowed. / Final Exam 只能添加一次。");
        }
        const weight = readNumber(row.querySelector(".assessment-weight"), `Weight for ${name} / ${name} 的权重`, false, false);
        const score = readNumber(row.querySelector(".assessment-score"), `Score for ${name} / ${name} 的分数`, true, true);
        total += weight;
        return { name, category, weight, score };
    });
    if (total > 100.000001) {
        throw new Error(`Total weight is ${Number(total.toFixed(2))}%; it cannot exceed 100%. / 当前权重合计 ${Number(total.toFixed(2))}%，不能超过 100%。`);
    }
    if (!assessments.some(item => item.score !== null)) {
        throw new Error("Enter at least one completed score. / 请至少填写一个已完成分数。");
    }
    return { subject, target, assessments };
}

function updateWeightStatus() {
    let total = 0;
    list.querySelectorAll(".assessment-weight").forEach(input => {
        const value = Number(input.value);
        if (input.value && Number.isFinite(value)) total += value;
    });
    total = Number(total.toFixed(2));
    const valid = total <= 100.000001;
    const badge = document.querySelector("#weight-status");
    const unassigned = Math.max(0, Number((100 - total).toFixed(2)));
    badge.textContent = total ? `${total}% planned · ${unassigned}% unassigned` : "";
    badge.hidden = !total;
    badge.classList.toggle("valid", valid);
}

function showError(message) {
    errorBox.textContent = message;
}

function markDirty() {
    clearResult();
    formDirty = true;
    saveStatus.textContent = studentName
        ? "Unsaved changes / 有尚未保存的修改"
        : "Sign in to save courses. / 登录后可保存课程。";
}

function updateDeleteButton() {
    deleteCourseButton.disabled = !studentName || !savedCourses.value;
}

function updateAccount() {
    const signedIn = Boolean(studentName);
    document.querySelector(".gpa-account").hidden = !signedIn;
    if (loginButton) loginButton.hidden = signedIn;
    if (signedIn && loginDialog?.open) loginDialog.close();
    saveButton.hidden = !signedIn;
    document.querySelector("#gpa-student-panel").classList.toggle("hidden", !signedIn);
    document.querySelector("#gpa-student-name").textContent = studentName;
    saveButton.disabled = !signedIn;
    if (!signedIn) {
        savedCourses.replaceChildren(new Option("+ New course / 新建课程", ""));
        saveStatus.textContent = "Sign in to save courses. / 登录后可保存课程。";
    }
    updateDeleteButton();
}

function applySession(session, notify = true) {
    csrfToken = session.csrfToken || "";
    const nextName = session.role === "student" || session.role === "teacher" ? session.name : "";
    if (studentName && studentName !== nextName && initializationPromise) {
        startNewCourse(false);
        formDirty = false;
        accountError.textContent = "";
    }
    if (nextName && studentName !== nextName) saveStatus.textContent = formDirty ? "Unsaved changes / 有尚未保存的修改" : "";
    studentName = nextName;
    updateAccount();
    if (document.body.classList.contains("gpa-page")) CampusPassword.sync(session);
    if (notify) document.dispatchEvent(new CustomEvent("campus:gpa-session", { detail: session }));
}

async function ensureSession() {
    if (csrfToken) return;
    applySession(await api("/api/auth/session"));
}

async function calculate(request) {
    await ensureSession();
    return api("/api/gpa/calculate", { method: "POST", body: JSON.stringify(request) });
}

function renderResult(result) {
    document.querySelector(".gpa-results").hidden = false;
    document.querySelector("#current-grade").textContent = result.currentGrade;
    document.querySelector("#grade-level").textContent = `Level ${result.level}`;
    document.querySelector("#result-subject").textContent = `${result.subject} · Target ${result.target}%`;
    document.querySelector("#completed-weight").textContent = result.completedWeight;
    document.querySelector("#remaining-weight").textContent = result.remainingWeight;
    document.querySelector("#planned-weight").textContent = result.plannedWeight;
    document.querySelector("#unassigned-weight").textContent = result.unassignedWeight;
    document.querySelector("#weight-progress-bar").style.width = `${result.completedWeight}%`;
    document.querySelector("#required-grade").textContent = result.requiredRemainingAverage ?? "—";
    document.querySelector("#maximum-grade").textContent = result.maximumPossible;
    document.querySelector("#completed-count").textContent = `${result.completedCount} / ${result.assessmentCount}`;
    document.querySelector("#target-message").textContent = result.targetMessage;
    const headings = {
        ON_TRACK: "Your target is within reach.",
        ALREADY_REACHED: "Target secured.",
        NOT_POSSIBLE: "Target needs a rethink."
    };
    document.querySelector("#target-heading").textContent = headings[result.targetStatus] || "Target forecast";
    const requiredLabels = {
        ON_TRACK: "Average needed across all remaining course weight / 全部剩余课程所需加权平均分",
        ALREADY_REACHED: "Target secured / 即使剩余项目得 0 分也能达标",
        NOT_POSSIBLE: "No achievable remaining average / 无可达成的剩余平均分"
    };
    document.querySelector("#required-label").textContent = requiredLabels[result.targetStatus] || "Target forecast";
}

function clearResult() {
    document.querySelector(".gpa-results").hidden = true;
}

function formatSavedAt(value) {
    if (!value) return "";
    return new Intl.DateTimeFormat("en-GB", {
        year: "numeric", month: "short", day: "2-digit", hour: "2-digit", minute: "2-digit", hour12: false
    }).format(new Date(value));
}

async function refreshCourseList() {
    const owner = studentName;
    const courses = await api("/api/gpa/courses");
    if (!owner || owner !== studentName) return [];
    const currentSubject = subjectInput.value.trim().toLocaleLowerCase();
    savedCourses.replaceChildren(new Option("+ New course / 新建课程", ""));
    courses.forEach(course => savedCourses.add(new Option(course.subject, course.subject)));
    const matching = courses.find(course => course.subject.toLocaleLowerCase() === currentSubject);
    savedCourses.value = matching ? matching.subject : "";
    updateDeleteButton();
    return courses;
}

function applyCourse(course) {
    subjectInput.value = course.subject;
    targetInput.value = course.target;
    list.replaceChildren();
    course.assessments.forEach(addAssessment);
    renderResult(course.calculation);
    formDirty = false;
    errorBox.textContent = "";
    saveStatus.textContent = `Saved to server · ${formatSavedAt(course.updatedAt)} / 已保存到服务器`;
}

async function loadCourse(subject, restoring = false) {
    const owner = studentName;
    accountError.textContent = "";
    saveButton.disabled = true;
    try {
        const course = await api(`/api/gpa/course?subject=${encodeURIComponent(subject)}`);
        if (course && owner === studentName && (!restoring || !formDirty)) applyCourse(course);
    } catch (error) {
        accountError.textContent = error.message;
        if (error.status === 401) applySession({ role: "guest", csrfToken: "" });
    } finally {
        saveButton.disabled = !studentName;
        updateDeleteButton();
    }
}

async function restoreSavedCourse() {
    const courses = await refreshCourseList();
    const currentSubject = subjectInput.value.trim().toLocaleLowerCase();
    const matching = courses.find(course => course.subject.toLocaleLowerCase() === currentSubject);
    // Keep assessments entered as a guest, even if a course has the same title.
    if (formDirty || !studentName) return;
    const selected = matching || courses[0];
    if (selected) {
        savedCourses.value = selected.subject;
        await loadCourse(selected.subject, true);
    }
}

function startNewCourse(focus = true) {
    savedCourses.value = "";
    updateDeleteButton();
    subjectInput.value = "";
    targetInput.value = "";
    list.replaceChildren();
    addAssessment();
    clearResult();
    formDirty = true;
    errorBox.textContent = "";
    saveStatus.textContent = "New course — not saved yet. / 新课程尚未保存。";
    if (focus) subjectInput.focus();
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    errorBox.textContent = "";
    let request;
    try {
        request = collectRequest();
    } catch (error) {
        showError(error.message);
        return;
    }
    calculateButton.disabled = true;
    calculateButton.querySelector("span").firstChild.textContent = "Calculating… ";
    try {
        renderResult(await calculate(request));
    } catch (error) {
        showError(error.message);
    } finally {
        calculateButton.disabled = false;
        calculateButton.querySelector("span").firstChild.textContent = "Calculate my grade ";
    }
});

saveButton.addEventListener("click", async () => {
    errorBox.textContent = "";
    accountError.textContent = "";
    if (!studentName) {
        accountError.textContent = "Please sign in before saving. / 请先登录再保存成绩。";
        return;
    }
    let request;
    try {
        request = collectRequest();
    } catch (error) {
        showError(error.message);
        return;
    }
    saveButton.disabled = true;
    calculateButton.disabled = true;
    saveStatus.textContent = "Saving… / 正在保存…";
    try {
        const saved = await api("/api/gpa/course", { method: "PUT", body: JSON.stringify(request) });
        renderResult(saved.calculation);
        formDirty = false;
        saveStatus.textContent = `Saved to server · ${formatSavedAt(saved.savedAt)} / 已保存到服务器`;
        await refreshCourseList();
    } catch (error) {
        saveStatus.textContent = "Not saved / 尚未保存";
        showError(error.message);
        if (error.status === 401) {
            applySession({ role: "guest", csrfToken: "" });
            accountError.textContent = "Your session has expired. Please sign in again. / 登录已过期，请重新登录。";
        }
    } finally {
        saveButton.disabled = !studentName;
        calculateButton.disabled = false;
    }
});

deleteCourseButton.addEventListener("click", async () => {
    accountError.textContent = "";
    errorBox.textContent = "";
    const subject = savedCourses.value;
    if (!studentName || !subject) return;
    const confirmed = window.confirm(
        `Delete the saved course “${subject}”? This cannot be undone.\n确定删除已保存课程“${subject}”吗？此操作无法撤销。`);
    if (!confirmed) return;
    deleteCourseButton.disabled = true;
    saveButton.disabled = true;
    savedCourses.disabled = true;
    saveStatus.textContent = "Deleting… / 正在删除…";
    try {
        await api(`/api/gpa/course?subject=${encodeURIComponent(subject)}`, { method: "DELETE" });
        await refreshCourseList();
        startNewCourse();
        saveStatus.textContent = `Deleted ${subject} / 已删除课程 ${subject}`;
    } catch (error) {
        saveStatus.textContent = "Not deleted / 尚未删除";
        accountError.textContent = error.message;
        if (error.status === 401) {
            applySession({ role: "guest", csrfToken: "" });
            accountError.textContent = "Your session has expired. Please sign in again. / 登录已过期，请重新登录。";
        }
    } finally {
        savedCourses.disabled = false;
        saveButton.disabled = !studentName;
        updateDeleteButton();
    }
});

// The embedded calculator uses the main header's account dialog.
loginButton?.addEventListener("click", () => {
    loginError.textContent = "";
    loginDialog.showModal();
    document.querySelector("#gpa-student-name-input").focus();
    prepareGpaTurnstile();
});
loginDialog?.querySelector(".dialog-close").addEventListener("click", () => loginDialog.close());
loginDialog?.addEventListener("close", () => document.querySelector("#gpa-login-form").reset());
document.querySelector("#gpa-login-form")?.addEventListener("submit", async event => {
    event.preventDefault();
    loginError.textContent = "";
    const button = document.querySelector("#gpa-login-button");
    const name = document.querySelector("#gpa-student-name-input").value.trim();
    if (!name) {
        loginError.textContent = "Enter your student name. / 请输入学生姓名。";
        return;
    }
    button.disabled = true;
    try {
        const turnstileToken = await requireGpaTurnstile();
        const session = await api("/api/auth/student/login", { method: "POST", body: JSON.stringify({ name, password: document.querySelector("#gpa-password").value, turnstileToken }) });
        document.querySelector("#gpa-password").value = "";
        applySession(session);
        saveStatus.textContent = "Signed in — select Save to server after reviewing your grades. / 已登录，核对成绩后点击保存。";
        await restoreSavedCourse();
    } catch (error) {
        (loginDialog.open ? loginError : accountError).textContent = error.message;
    } finally {
        if (turnstileEnabled) CampusTurnstile.reset("gpa-turnstile");
        button.disabled = false;
    }
});

document.querySelector("#gpa-logout-button").addEventListener("click", async () => {
    accountError.textContent = "";
    try {
        await api("/api/auth/logout", { method: "POST" });
        applySession({ role: "guest", csrfToken: "" });
    } catch (error) {
        accountError.textContent = error.message;
    }
});

savedCourses.addEventListener("change", () => {
    if (savedCourses.value) loadCourse(savedCourses.value);
    else startNewCourse();
});

[subjectInput, targetInput].forEach(input => input.addEventListener("input", markDirty));
addButton.addEventListener("click", () => {
    addAssessment();
    markDirty();
});

let initializationPromise = null;

function initialize() {
    if (initializationPromise) return initializationPromise;
    initializationPromise = (async () => {
        addAssessment();
        formDirty = false;
        try {
            const [session, settings] = await Promise.all([
                api("/api/auth/session"),
                api("/api/settings/public")
            ]);
            turnstileEnabled = Boolean(settings.turnstileEnabled);
            window.CampusSkin?.apply(settings.siteSkin);
            applySlogans(settings);
            CampusTurnstile.configure(settings);
            applySession(session, Boolean(loginDialog));
            if (studentName) await restoreSavedCourse();
        } catch (error) {
            errorBox.textContent = error.message;
        }
    })();
    return initializationPromise;
}

function setSession(session) {
    const wasSignedIn = Boolean(studentName);
    applySession(session, false);
    if (initializationPromise && studentName && !wasSignedIn) {
        restoreSavedCourse().catch(error => { accountError.textContent = error.message; });
    }
}

if (loginDialog) {
    CampusPassword.bind(api, session => {
        applySession(session, false);
        saveStatus.textContent = "Password saved / 密码已保存";
    });
}

return { initialize, setSession, applySlogans };
})();

if (document.body.classList.contains("gpa-page")) window.CampusGpa.initialize();
