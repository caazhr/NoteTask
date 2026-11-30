/**
 * NoteTask - Logika Halaman Tugas (CRUD, Pencarian, Filter, Ubah Status)
 */

let tasksCache = [];
let taskCategories = [];
let editingTaskId = null;
let deletingTaskId = null;
let searchDebounceTimer = null;

document.addEventListener("DOMContentLoaded", async () => {
    NoteTask.initAppShell();
    const user = await NoteTask.requireAuth();
    if (!user) return;

    bindTaskEvents();
    await loadCategoryOptions();
    await loadTasks();
});

function bindTaskEvents() {
    document.getElementById("btnAddTask").addEventListener("click", () => openTaskModal());
    document.getElementById("closeTaskModal").addEventListener("click", closeTaskModal);
    document.getElementById("cancelTaskBtn").addEventListener("click", closeTaskModal);

    document.getElementById("closeDeleteTaskModal").addEventListener("click", closeDeleteTaskModal);
    document.getElementById("cancelDeleteTaskBtn").addEventListener("click", closeDeleteTaskModal);
    document.getElementById("confirmDeleteTaskBtn").addEventListener("click", handleConfirmDeleteTask);

    document.getElementById("taskModal").addEventListener("click", (e) => {
        if (e.target.id === "taskModal") closeTaskModal();
    });
    document.getElementById("deleteTaskModal").addEventListener("click", (e) => {
        if (e.target.id === "deleteTaskModal") closeDeleteTaskModal();
    });

    document.getElementById("taskForm").addEventListener("submit", handleSaveTask);

    // Filter & Pencarian
    document.getElementById("searchInput").addEventListener("input", () => {
        clearTimeout(searchDebounceTimer);
        searchDebounceTimer = setTimeout(() => loadTasks(), 250);
    });
    document.getElementById("filterCategory").addEventListener("change", () => loadTasks());
    document.getElementById("filterStatus").addEventListener("change", () => loadTasks());
    document.getElementById("resetFilterBtn").addEventListener("click", () => {
        document.getElementById("searchInput").value = "";
        document.getElementById("filterCategory").value = "";
        document.getElementById("filterStatus").value = "";
        loadTasks();
    });
}

async function loadCategoryOptions() {
    try {
        const res = await NoteTask.request("/api/categories");
        taskCategories = res.data || [];

        const filterSelect = document.getElementById("filterCategory");
        const modalSelect = document.getElementById("taskCategory");

        filterSelect.innerHTML =
            `<option value="">Semua Kategori</option><option value="none">Tanpa Kategori</option>` +
            taskCategories
                .map((c) => `<option value="${c.id}">${NoteTask.escapeHtml(c.category_name)}</option>`)
                .join("");

        modalSelect.innerHTML =
            `<option value="">-- Pilih Kategori (Opsional) --</option>` +
            taskCategories
                .map((c) => `<option value="${c.id}">${NoteTask.escapeHtml(c.category_name)}</option>`)
                .join("");
    } catch (err) {
        NoteTask.showToast("Gagal memuat pilihan kategori.", "error");
    }
}

async function loadTasks() {
    const search = document.getElementById("searchInput").value.trim();
    const categoryId = document.getElementById("filterCategory").value;
    const status = document.getElementById("filterStatus").value;

    const params = new URLSearchParams();
    if (search) params.set("search", search);
    if (categoryId) params.set("category_id", categoryId);
    if (status) params.set("status", status);

    const query = params.toString() ? "?" + params.toString() : "";

    try {
        const res = await NoteTask.request("/api/tasks" + query);
        tasksCache = res.data || [];
        renderTasksTable();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memuat daftar tugas.", "error");
    }
}

function getStatusSelectClass(status) {
    if (status === "Selesai") return "status-selesai";
    if (status === "Sedang Dikerjakan") return "status-sedang";
    return "status-belum";
}

function renderTasksTable() {
    const tbody = document.getElementById("tasksTableBody");
    const countEl = document.getElementById("tasksCountLabel");
    if (countEl) {
        countEl.textContent = `Menampilkan ${tasksCache.length} tugas`;
    }

    if (tasksCache.length === 0) {
        tbody.innerHTML = `
            <tr>
                <td colspan="6">
                    <div class="empty-state">
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                            <rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect>
                            <line x1="16" y1="2" x2="16" y2="6"></line>
                            <line x1="8" y1="2" x2="8" y2="6"></line>
                            <line x1="3" y1="10" x2="21" y2="10"></line>
                        </svg>
                        <h4>Tidak ada tugas ditemukan</h4>
                        <p>Klik tombol "Tambah Tugas" untuk mencatat tugas baru atau sesuaikan filter pencarian Anda.</p>
                    </div>
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = tasksCache
        .map((task) => {
            const categoryBadge = task.category_name
                ? `<span class="badge badge-category">${NoteTask.escapeHtml(task.category_name)}</span>`
                : `<span class="badge badge-neutral">Tanpa Kategori</span>`;

            const overdue = NoteTask.isOverdue(task.deadline, task.status);
            const deadlineCell = task.deadline
                ? `<div>${NoteTask.formatDate(task.deadline)}</div>${
                      overdue ? '<span class="badge badge-overdue" style="margin-top:4px;">Terlewat</span>' : ""
                  }`
                : `<span style="color: var(--color-text-muted);">-</span>`;

            const descHtml = task.description
                ? `<div class="task-desc-cell" title="${NoteTask.escapeHtml(task.description)}">${NoteTask.escapeHtml(task.description)}</div>`
                : "";

            return `
                <tr>
                    <td>
                        <div class="task-title-cell">${NoteTask.escapeHtml(task.title)}</div>
                        ${descHtml}
                    </td>
                    <td>${categoryBadge}</td>
                    <td>${deadlineCell}</td>
                    <td>
                        <select class="status-select ${getStatusSelectClass(task.status)}"
                                aria-label="Status tugas"
                                onchange="changeTaskStatus(${task.id}, this)">
                            <option value="Belum Dikerjakan" ${task.status === "Belum Dikerjakan" ? "selected" : ""}>Belum Dikerjakan</option>
                            <option value="Sedang Dikerjakan" ${task.status === "Sedang Dikerjakan" ? "selected" : ""}>Sedang Dikerjakan</option>
                            <option value="Selesai" ${task.status === "Selesai" ? "selected" : ""}>Selesai</option>
                        </select>
                    </td>
                    <td>${NoteTask.formatDate(task.created_at)}</td>
                    <td>
                        <div class="table-actions">
                            <button type="button" class="btn btn-secondary btn-sm" onclick="editTask(${task.id})">Edit</button>
                            <button type="button" class="btn btn-danger btn-sm" onclick="askDeleteTask(${task.id})">Hapus</button>
                        </div>
                    </td>
                </tr>
            `;
        })
        .join("");
}

function openTaskModal(task = null) {
    editingTaskId = task ? task.id : null;
    document.getElementById("taskModalTitle").textContent = task ? "Edit Tugas" : "Tambah Tugas Baru";
    document.getElementById("taskTitle").value = task ? task.title : "";
    document.getElementById("taskDescription").value = task ? task.description || "" : "";
    document.getElementById("taskCategory").value = task && task.category_id ? String(task.category_id) : "";
    document.getElementById("taskDeadline").value = task && task.deadline ? task.deadline.slice(0, 10) : "";
    document.getElementById("taskStatus").value = task ? task.status : "Belum Dikerjakan";
    document.getElementById("saveTaskBtn").textContent = task ? "Simpan Perubahan" : "Simpan Tugas";

    document.getElementById("taskModal").classList.add("open");
    setTimeout(() => document.getElementById("taskTitle").focus(), 50);
}

function closeTaskModal() {
    document.getElementById("taskModal").classList.remove("open");
    editingTaskId = null;
}

window.editTask = function (id) {
    const task = tasksCache.find((t) => t.id === id);
    if (task) openTaskModal(task);
};

window.changeTaskStatus = async function (id, selectEl) {
    const newStatus = selectEl.value;
    selectEl.disabled = true;
    try {
        await NoteTask.request(`/api/tasks/${id}/status`, {
            method: "PATCH",
            body: { status: newStatus },
        });
        NoteTask.showToast(`Status tugas diubah menjadi "${newStatus}".`);
        await loadTasks();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memperbarui status tugas.", "error");
        await loadTasks();
    } finally {
        selectEl.disabled = false;
    }
};

window.askDeleteTask = function (id) {
    const task = tasksCache.find((t) => t.id === id);
    if (!task) return;
    deletingTaskId = id;
    document.getElementById("deleteTaskText").textContent =
        `Apakah Anda yakin ingin menghapus tugas "${task.title}"? Tindakan ini tidak dapat dibatalkan.`;
    document.getElementById("deleteTaskModal").classList.add("open");
};

function closeDeleteTaskModal() {
    document.getElementById("deleteTaskModal").classList.remove("open");
    deletingTaskId = null;
}

async function handleSaveTask(e) {
    e.preventDefault();
    const title = document.getElementById("taskTitle").value.trim();
    const description = document.getElementById("taskDescription").value.trim();
    const categoryRaw = document.getElementById("taskCategory").value;
    const deadline = document.getElementById("taskDeadline").value || null;
    const status = document.getElementById("taskStatus").value;
    const saveBtn = document.getElementById("saveTaskBtn");

    if (!title) {
        NoteTask.showToast("Judul tugas wajib diisi.", "error");
        return;
    }

    const payload = {
        title,
        description,
        category_id: categoryRaw ? parseInt(categoryRaw, 10) : null,
        deadline,
        status,
    };

    saveBtn.disabled = true;
    try {
        if (editingTaskId) {
            await NoteTask.request(`/api/tasks/${editingTaskId}`, {
                method: "PUT",
                body: payload,
            });
            NoteTask.showToast("Tugas berhasil diperbarui.");
        } else {
            await NoteTask.request("/api/tasks", {
                method: "POST",
                body: payload,
            });
            NoteTask.showToast("Tugas baru berhasil ditambahkan.");
        }
        closeTaskModal();
        await loadTasks();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        saveBtn.disabled = false;
    }
}

async function handleConfirmDeleteTask() {
    if (!deletingTaskId) return;
    const btn = document.getElementById("confirmDeleteTaskBtn");
    btn.disabled = true;
    try {
        await NoteTask.request(`/api/tasks/${deletingTaskId}`, { method: "DELETE" });
        NoteTask.showToast("Tugas berhasil dihapus.");
        closeDeleteTaskModal();
        await loadTasks();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        btn.disabled = false;
    }
}
