/**
 * NoteTask - Logika Halaman Kalender Tugas
 */

const MONTH_NAMES = [
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember"
];

let calTasks = [];
let calSearchQuery = "";
let viewYear = new Date().getFullYear();
let viewMonth = new Date().getMonth(); // 0-11
let selectedIsoDate = toIsoDate(new Date());

document.addEventListener("DOMContentLoaded", async () => {
    NoteTask.initAppShell();
    const user = await NoteTask.requireAuth();
    if (!user) return;

    bindCalendarEvents();
    await Promise.all([loadCalendarTasks(), loadCalendarCategories()]);
});

function toIsoDate(dateObj) {
    const y = dateObj.getFullYear();
    const m = String(dateObj.getMonth() + 1).padStart(2, "0");
    const d = String(dateObj.getDate()).padStart(2, "0");
    return `${y}-${m}-${d}`;
}

function bindCalendarEvents() {
    document.getElementById("prevMonthBtn").addEventListener("click", () => {
        viewMonth--;
        if (viewMonth < 0) {
            viewMonth = 11;
            viewYear--;
        }
        renderCalendar();
    });

    document.getElementById("nextMonthBtn").addEventListener("click", () => {
        viewMonth++;
        if (viewMonth > 11) {
            viewMonth = 0;
            viewYear++;
        }
        renderCalendar();
    });

    document.getElementById("todayBtn").addEventListener("click", () => {
        const now = new Date();
        viewYear = now.getFullYear();
        viewMonth = now.getMonth();
        selectedIsoDate = toIsoDate(now);
        renderCalendar();
        renderSelectedDatePanel();
    });

    document.getElementById("calendarSearchInput").addEventListener("input", (e) => {
        calSearchQuery = e.target.value.trim().toLowerCase();
        renderCalendar();
        renderSelectedDatePanel();
    });

    // Modal tambah tugas
    const modal = document.getElementById("calTaskModal");
    const openWithSelected = () => {
        document.getElementById("calTaskForm").reset();
        document.getElementById("calTaskDeadline").value = selectedIsoDate;
        modal.classList.add("open");
        setTimeout(() => document.getElementById("calTaskTitle").focus(), 50);
    };

    document.getElementById("calAddTaskBtn").addEventListener("click", openWithSelected);
    document.getElementById("addForDateBtn").addEventListener("click", openWithSelected);
    document.getElementById("closeCalTaskModal").addEventListener("click", () => modal.classList.remove("open"));
    document.getElementById("cancelCalTaskBtn").addEventListener("click", () => modal.classList.remove("open"));
    modal.addEventListener("click", (e) => {
        if (e.target.id === "calTaskModal") modal.classList.remove("open");
    });

    document.getElementById("calTaskForm").addEventListener("submit", handleCreateCalendarTask);
}

async function loadCalendarCategories() {
    try {
        const res = await NoteTask.request("/api/categories");
        const categories = res.data || [];
        const select = document.getElementById("calTaskCategory");
        if (!select) return;
        select.innerHTML =
            `<option value="">-- Pilih Kategori (Opsional) --</option>` +
            categories
                .map((c) => `<option value="${c.id}">${NoteTask.escapeHtml(c.category_name)}</option>`)
                .join("");
    } catch {
        // Kategori opsional
    }
}

async function loadCalendarTasks() {
    try {
        const res = await NoteTask.request("/api/tasks");
        calTasks = res.data || [];
        renderCalendar();
        renderSelectedDatePanel();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memuat jadwal tugas.", "error");
    }
}

function getFilteredCalendarTasks() {
    if (!calSearchQuery) return calTasks;
    return calTasks.filter((t) => (t.title || "").toLowerCase().includes(calSearchQuery));
}

function pillClassForStatus(status) {
    if (status === "Selesai") return "pill-selesai";
    if (status === "Sedang Dikerjakan") return "pill-sedang";
    return "pill-belum";
}

function renderCalendar() {
    const labelEl = document.getElementById("calendarMonthLabel");
    const gridEl = document.getElementById("calendarGrid");
    labelEl.textContent = `${MONTH_NAMES[viewMonth]} ${viewYear}`;

    const tasksByDate = {};
    for (const task of getFilteredCalendarTasks()) {
        if (!task.deadline) continue;
        const key = String(task.deadline).slice(0, 10);
        if (!tasksByDate[key]) tasksByDate[key] = [];
        tasksByDate[key].push(task);
    }

    const firstDayOfMonth = new Date(viewYear, viewMonth, 1);
    const startWeekday = firstDayOfMonth.getDay(); // 0=Min ... 6=Sab
    const daysInMonth = new Date(viewYear, viewMonth + 1, 0).getDate();
    const prevMonthDays = new Date(viewYear, viewMonth, 0).getDate();
    const todayIso = toIsoDate(new Date());

    const totalCells = Math.ceil((startWeekday + daysInMonth) / 7) * 7;
    const cellsHtml = [];

    for (let i = 0; i < totalCells; i++) {
        let cellYear = viewYear;
        let cellMonth = viewMonth;
        let dayNum;
        let isOtherMonth = false;

        if (i < startWeekday) {
            isOtherMonth = true;
            dayNum = prevMonthDays - startWeekday + i + 1;
            cellMonth = viewMonth - 1;
            if (cellMonth < 0) {
                cellMonth = 11;
                cellYear--;
            }
        } else if (i >= startWeekday + daysInMonth) {
            isOtherMonth = true;
            dayNum = i - (startWeekday + daysInMonth) + 1;
            cellMonth = viewMonth + 1;
            if (cellMonth > 11) {
                cellMonth = 0;
                cellYear++;
            }
        } else {
            dayNum = i - startWeekday + 1;
        }

        const iso = `${cellYear}-${String(cellMonth + 1).padStart(2, "0")}-${String(dayNum).padStart(2, "0")}`;
        const dayTasks = tasksByDate[iso] || [];
        const isToday = iso === todayIso;
        const isSelected = iso === selectedIsoDate;

        const classes = ["calendar-cell"];
        if (isOtherMonth) classes.push("other-month");
        if (isToday) classes.push("is-today");
        if (isSelected) classes.push("is-selected");

        const visiblePills = dayTasks
            .slice(0, 2)
            .map(
                (t) =>
                    `<div class="calendar-event-pill ${pillClassForStatus(t.status)}" title="${NoteTask.escapeHtml(t.title)}">${NoteTask.escapeHtml(t.title)}</div>`
            )
            .join("");

        const moreHtml =
            dayTasks.length > 2
                ? `<div class="calendar-more-label">+${dayTasks.length - 2} lagi</div>`
                : "";

        cellsHtml.push(`
            <button type="button" class="${classes.join(" ")}" onclick="selectCalendarDate('${iso}')">
                <div class="calendar-day-num">
                    <span>${dayNum}</span>
                    ${isToday ? '<span class="calendar-today-dot" title="Hari ini"></span>' : ""}
                </div>
                ${visiblePills}
                ${moreHtml}
            </button>
        `);
    }

    gridEl.innerHTML = cellsHtml.join("");
}

window.selectCalendarDate = function (isoDate) {
    selectedIsoDate = isoDate;
    renderCalendar();
    renderSelectedDatePanel();
};

function renderSelectedDatePanel() {
    const heading = document.getElementById("selectedDateHeading");
    const countEl = document.getElementById("selectedDateCount");
    const listEl = document.getElementById("selectedDateTasks");

    heading.textContent = NoteTask.formatDate(selectedIsoDate);

    const dayTasks = getFilteredCalendarTasks().filter(
        (t) => t.deadline && String(t.deadline).slice(0, 10) === selectedIsoDate
    );

    countEl.textContent =
        dayTasks.length === 0
            ? "Tidak ada deadline tugas pada tanggal ini"
            : `${dayTasks.length} tugas dengan deadline pada tanggal ini`;

    if (dayTasks.length === 0) {
        listEl.innerHTML = `
            <div class="empty-state">
                <h4>Jadwal kosong</h4>
                <p>Klik tombol di bawah untuk menambahkan tugas dengan deadline ${NoteTask.formatDate(selectedIsoDate)}.</p>
            </div>
        `;
        return;
    }

    listEl.innerHTML = dayTasks
        .map((task) => {
            const isDone = task.status === "Selesai";
            const catHtml = task.category_name
                ? `<span class="badge badge-category">${NoteTask.escapeHtml(task.category_name)}</span>`
                : `<span class="badge badge-neutral">Umum</span>`;

            return `
                <div class="deadline-item">
                    <input
                        type="checkbox"
                        class="task-checkbox"
                        style="margin-top: 4px;"
                        aria-label="Tandai selesai"
                        ${isDone ? "checked" : ""}
                        onchange="toggleCalendarTask(${task.id}, this.checked)"
                    >
                    <div class="deadline-item-body">
                        <div class="deadline-item-title ${isDone ? "task-done-text" : ""}">
                            ${NoteTask.escapeHtml(task.title)}
                        </div>
                        ${
                            task.description
                                ? `<div style="font-size:0.78rem; color:var(--color-text-muted); margin-top:2px;">${NoteTask.escapeHtml(task.description)}</div>`
                                : ""
                        }
                        <div class="deadline-item-meta">
                            ${catHtml}
                            <span class="badge ${NoteTask.statusBadgeClass(task.status)}">${NoteTask.escapeHtml(task.status)}</span>
                        </div>
                    </div>
                </div>
            `;
        })
        .join("");
}

window.toggleCalendarTask = async function (taskId, markDone) {
    const newStatus = markDone ? "Selesai" : "Belum Dikerjakan";
    try {
        await NoteTask.request(`/api/tasks/${taskId}/status`, {
            method: "PATCH",
            body: { status: newStatus },
        });
        NoteTask.showToast(`Status tugas diubah menjadi "${newStatus}".`);
        await loadCalendarTasks();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memperbarui status tugas.", "error");
        await loadCalendarTasks();
    }
};

async function handleCreateCalendarTask(e) {
    e.preventDefault();
    const title = document.getElementById("calTaskTitle").value.trim();
    const description = document.getElementById("calTaskDescription").value.trim();
    const categoryRaw = document.getElementById("calTaskCategory").value;
    const deadline = document.getElementById("calTaskDeadline").value || selectedIsoDate;
    const status = document.getElementById("calTaskStatus").value;
    const btn = document.getElementById("saveCalTaskBtn");

    if (!title) {
        NoteTask.showToast("Judul tugas wajib diisi.", "error");
        return;
    }

    btn.disabled = true;
    try {
        await NoteTask.request("/api/tasks", {
            method: "POST",
            body: {
                title,
                description,
                category_id: categoryRaw ? parseInt(categoryRaw, 10) : null,
                deadline,
                status,
            },
        });
        NoteTask.showToast("Tugas berhasil ditambahkan ke kalender.");
        document.getElementById("calTaskModal").classList.remove("open");
        selectedIsoDate = deadline;
        await loadCalendarTasks();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal menambahkan tugas.", "error");
    } finally {
        btn.disabled = false;
    }
}
