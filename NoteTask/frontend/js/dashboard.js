/**
 * NoteTask - Logika Halaman Dashboard
 */

document.addEventListener("DOMContentLoaded", async () => {
    NoteTask.initAppShell();
    const user = await NoteTask.requireAuth();
    if (!user) return;

    const firstName = NoteTask.getFirstName(user.full_name, user.username || "Mahasiswa");
    const greetingEl = document.getElementById("dashboardGreeting");
    if (greetingEl) {
        greetingEl.textContent = `Selamat datang, ${firstName}!!`;
    }

    bindDashboardModalEvents();
    await Promise.all([loadDashboard(), loadDashCategories()]);
});

function bindDashboardModalEvents() {
    const modal = document.getElementById("dashTaskModal");
    const openBtn = document.getElementById("dashAddTaskBtn");
    const closeBtn = document.getElementById("closeDashTaskModal");
    const cancelBtn = document.getElementById("cancelDashTaskBtn");
    const form = document.getElementById("dashTaskForm");

    function openModal() {
        form.reset();
        modal.classList.add("open");
        setTimeout(() => document.getElementById("dashTaskTitle").focus(), 50);
    }

    function closeModal() {
        modal.classList.remove("open");
    }

    if (openBtn) openBtn.addEventListener("click", openModal);
    if (closeBtn) closeBtn.addEventListener("click", closeModal);
    if (cancelBtn) cancelBtn.addEventListener("click", closeModal);
    if (modal) {
        modal.addEventListener("click", (e) => {
            if (e.target.id === "dashTaskModal") closeModal();
        });
    }

    if (form) {
        form.addEventListener("submit", async (e) => {
            e.preventDefault();
            const title = document.getElementById("dashTaskTitle").value.trim();
            const description = document.getElementById("dashTaskDescription").value.trim();
            const categoryRaw = document.getElementById("dashTaskCategory").value;
            const deadline = document.getElementById("dashTaskDeadline").value || null;
            const status = document.getElementById("dashTaskStatus").value;
            const saveBtn = document.getElementById("saveDashTaskBtn");

            if (!title) {
                NoteTask.showToast("Judul tugas wajib diisi.", "error");
                return;
            }

            saveBtn.disabled = true;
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
                NoteTask.showToast("Tugas baru berhasil ditambahkan.");
                closeModal();
                await loadDashboard();
            } catch (err) {
                NoteTask.showToast(err.message || "Gagal menambahkan tugas.", "error");
            } finally {
                saveBtn.disabled = false;
            }
        });
    }
}

async function loadDashCategories() {
    try {
        const res = await NoteTask.request("/api/categories");
        const categories = res.data || [];
        const select = document.getElementById("dashTaskCategory");
        if (!select) return;
        select.innerHTML =
            `<option value="">-- Pilih Kategori (Opsional) --</option>` +
            categories
                .map((c) => `<option value="${c.id}">${NoteTask.escapeHtml(c.category_name)}</option>`)
                .join("");
    } catch {
        // Diabaikan jika kategori belum tersedia
    }
}

async function loadDashboard() {
    try {
        const res = await NoteTask.request("/api/dashboard");
        const { summary, recent_tasks, upcoming_tasks } = res.data;

        document.getElementById("statTotal").textContent = summary.total_tasks ?? 0;
        document.getElementById("statUnfinished").textContent = summary.unfinished_tasks ?? 0;
        const hintEl = document.getElementById("statNotStartedHint");
        if (hintEl) {
            hintEl.textContent = `${summary.not_started_tasks ?? 0} belum dikerjakan`;
        }
        document.getElementById("statInProgress").textContent = summary.in_progress_tasks ?? 0;
        document.getElementById("statCompleted").textContent = summary.completed_tasks ?? 0;

        renderRecentTasksTable(recent_tasks || []);
        renderUpcomingDeadlines(upcoming_tasks || []);
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memuat data dashboard.", "error");
    }
}

function renderRecentTasksTable(tasks) {
    const tbody = document.getElementById("recentTasksBody");
    if (!tbody) return;

    if (tasks.length === 0) {
        tbody.innerHTML = `
            <tr>
                <td colspan="5">
                    <div class="empty-state">
                        <h4>Belum ada tugas</h4>
                        <p>Klik tombol <strong>+ Tambah Tugas</strong> untuk mulai mencatat tugas Anda.</p>
                    </div>
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = tasks
        .map((task) => {
            const isDone = task.status === "Selesai";
            const catHtml = task.category_name
                ? `<span class="badge badge-category">${NoteTask.escapeHtml(task.category_name)}</span>`
                : `<span class="badge badge-neutral">Umum</span>`;
            const overdue = NoteTask.isOverdue(task.deadline, task.status);
            const deadlineHtml = task.deadline
                ? `${NoteTask.formatDate(task.deadline)}${overdue ? ' <span class="badge badge-overdue">Terlewat</span>' : ""}`
                : `<span style="color: var(--color-text-muted);">-</span>`;

            return `
                <tr>
                    <td>
                        <input
                            type="checkbox"
                            class="task-checkbox"
                            aria-label="Tandai selesai"
                            ${isDone ? "checked" : ""}
                            onchange="toggleDashboardTask(${task.id}, this.checked)"
                        >
                    </td>
                    <td class="${isDone ? "task-done-text" : ""}" style="font-weight: 500;">
                        ${NoteTask.escapeHtml(task.title)}
                    </td>
                    <td>${catHtml}</td>
                    <td>${deadlineHtml}</td>
                    <td>
                        <span class="badge ${NoteTask.statusBadgeClass(task.status)}">
                            ${NoteTask.escapeHtml(task.status)}
                        </span>
                    </td>
                </tr>
            `;
        })
        .join("");
}

function renderUpcomingDeadlines(tasks) {
    const container = document.getElementById("upcomingTasksList");
    if (!container) return;

    if (tasks.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h4>Tidak ada deadline dekat</h4>
                <p>Tugas aktif yang memiliki tanggal deadline akan muncul di sini.</p>
            </div>
        `;
        return;
    }

    container.innerHTML = tasks
        .map((task) => {
            const overdue = NoteTask.isOverdue(task.deadline, task.status);
            const catText = task.category_name ? NoteTask.escapeHtml(task.category_name) : "Tanpa Kategori";

            return `
                <div class="deadline-item">
                    <button
                        type="button"
                        class="deadline-circle-btn"
                        title="Tandai selesai"
                        aria-label="Tandai ${NoteTask.escapeHtml(task.title)} selesai"
                        onclick="toggleDashboardTask(${task.id}, true)"
                    ></button>
                    <div class="deadline-item-body">
                        <div class="deadline-item-title">${NoteTask.escapeHtml(task.title)}</div>
                        <div class="deadline-item-meta">
                            <span>${catText}</span>
                            <span>&bull;</span>
                            <strong>${NoteTask.formatDate(task.deadline)}</strong>
                            ${overdue ? '<span class="badge badge-overdue">Terlewat</span>' : ""}
                        </div>
                    </div>
                </div>
            `;
        })
        .join("");
}

window.toggleDashboardTask = async function (taskId, markDone) {
    const newStatus = markDone ? "Selesai" : "Belum Dikerjakan";
    try {
        await NoteTask.request(`/api/tasks/${taskId}/status`, {
            method: "PATCH",
            body: { status: newStatus },
        });
        NoteTask.showToast(`Status tugas diubah menjadi "${newStatus}".`);
        await loadDashboard();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memperbarui status tugas.", "error");
        await loadDashboard();
    }
};
