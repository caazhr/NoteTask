/**
 * NoteTask - Logika Halaman Kategori (CRUD Kategori)
 */

let categoriesCache = [];
let categorySearchQuery = "";
let editingCategoryId = null;
let deletingCategoryId = null;

document.addEventListener("DOMContentLoaded", async () => {
    NoteTask.initAppShell();
    const user = await NoteTask.requireAuth();
    if (!user) return;

    bindCategoryEvents();
    await loadCategories();
});

function bindCategoryEvents() {
    document.getElementById("btnAddCategory").addEventListener("click", () => openCategoryModal());
    document.getElementById("closeCategoryModal").addEventListener("click", closeCategoryModal);
    document.getElementById("cancelCategoryBtn").addEventListener("click", closeCategoryModal);

    document.getElementById("closeDeleteModal").addEventListener("click", closeDeleteModal);
    document.getElementById("cancelDeleteBtn").addEventListener("click", closeDeleteModal);
    document.getElementById("confirmDeleteBtn").addEventListener("click", handleConfirmDelete);

    document.getElementById("categoryModal").addEventListener("click", (e) => {
        if (e.target.id === "categoryModal") closeCategoryModal();
    });
    document.getElementById("deleteModal").addEventListener("click", (e) => {
        if (e.target.id === "deleteModal") closeDeleteModal();
    });

    document.getElementById("categoryForm").addEventListener("submit", handleSaveCategory);

    const searchInput = document.getElementById("categorySearchInput");
    if (searchInput) {
        searchInput.addEventListener("input", (e) => {
            categorySearchQuery = e.target.value.trim().toLowerCase();
            renderCategories();
        });
    }
}

async function loadCategories() {
    const grid = document.getElementById("categoriesGrid");
    try {
        const res = await NoteTask.request("/api/categories");
        categoriesCache = res.data || [];
        renderCategories();
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memuat daftar kategori.", "error");
        grid.innerHTML = `<div class="card"><div class="empty-state"><h4>Gagal memuat kategori</h4><p>${NoteTask.escapeHtml(err.message)}</p></div></div>`;
    }
}

function renderCategories() {
    const grid = document.getElementById("categoriesGrid");
    const countLabel = document.getElementById("categoryTotalLabel");
    const filtered = categorySearchQuery
        ? categoriesCache.filter((c) => (c.category_name || "").toLowerCase().includes(categorySearchQuery))
        : categoriesCache;

    if (countLabel) {
        countLabel.textContent = `${filtered.length} kategori tersimpan`;
    }

    if (filtered.length === 0) {
        const emptyTitle = categorySearchQuery ? "Kategori tidak ditemukan" : "Belum ada kategori tugas";
        const emptyMsg = categorySearchQuery
            ? `Tidak ada kategori yang cocok dengan "${NoteTask.escapeHtml(categorySearchQuery)}".`
            : "Tambahkan kategori seperti Kuliah, Organisasi, Pribadi, atau Proyek untuk mengelompokkan tugas Anda.";
        grid.innerHTML = `
            <div class="card" style="grid-column: 1 / -1;">
                <div class="empty-state">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M20.59 13.41l-7.17 7.17a2 2 0 0 1-2.83 0L2 12V2h10l8.59 8.59a2 2 0 0 1 0 2.82z"></path>
                        <line x1="7" y1="7" x2="7.01" y2="7"></line>
                    </svg>
                    <h4>${emptyTitle}</h4>
                    <p>${emptyMsg}</p>
                </div>
            </div>
        `;
        return;
    }

    grid.innerHTML = filtered
        .map(
            (cat) => `
            <div class="category-card">
                <div class="category-card-top">
                    <div>
                        <div class="category-name">${NoteTask.escapeHtml(cat.category_name)}</div>
                        <div class="category-meta">
                            ${cat.task_count || 0} tugas &bull; Dibuat ${NoteTask.formatDate(cat.created_at)}
                        </div>
                    </div>
                    <div class="category-badge-icon">
                        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                            <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"></path>
                        </svg>
                    </div>
                </div>
                <div class="category-actions">
                    <button type="button" class="btn btn-secondary btn-sm" onclick="editCategory(${cat.id})">Edit</button>
                    <button type="button" class="btn btn-danger btn-sm" onclick="askDeleteCategory(${cat.id})">Hapus</button>
                </div>
            </div>
        `
        )
        .join("");
}

function openCategoryModal(category = null) {
    editingCategoryId = category ? category.id : null;
    document.getElementById("categoryModalTitle").textContent = category
        ? "Edit Kategori"
        : "Tambah Kategori Baru";
    document.getElementById("categoryNameInput").value = category ? category.category_name : "";
    document.getElementById("saveCategoryBtn").textContent = category ? "Simpan Perubahan" : "Tambah Kategori";
    document.getElementById("categoryModal").classList.add("open");
    setTimeout(() => document.getElementById("categoryNameInput").focus(), 50);
}

function closeCategoryModal() {
    document.getElementById("categoryModal").classList.remove("open");
    editingCategoryId = null;
}

window.editCategory = function (id) {
    const cat = categoriesCache.find((c) => c.id === id);
    if (cat) openCategoryModal(cat);
};

window.askDeleteCategory = function (id) {
    const cat = categoriesCache.find((c) => c.id === id);
    if (!cat) return;
    deletingCategoryId = id;
    document.getElementById("deleteCategoryText").textContent =
        `Apakah Anda yakin ingin menghapus kategori "${cat.category_name}"? Tugas yang menggunakan kategori ini tetap tersimpan tanpa kategori.`;
    document.getElementById("deleteModal").classList.add("open");
};

function closeDeleteModal() {
    document.getElementById("deleteModal").classList.remove("open");
    deletingCategoryId = null;
}

async function handleSaveCategory(e) {
    e.preventDefault();
    const input = document.getElementById("categoryNameInput");
    const category_name = input.value.trim();
    const saveBtn = document.getElementById("saveCategoryBtn");

    if (!category_name) {
        NoteTask.showToast("Nama kategori wajib diisi.", "error");
        return;
    }

    saveBtn.disabled = true;
    try {
        if (editingCategoryId) {
            await NoteTask.request(`/api/categories/${editingCategoryId}`, {
                method: "PUT",
                body: { category_name },
            });
            NoteTask.showToast("Kategori berhasil diperbarui.");
        } else {
            await NoteTask.request("/api/categories", {
                method: "POST",
                body: { category_name },
            });
            NoteTask.showToast("Kategori baru berhasil ditambahkan.");
        }
        closeCategoryModal();
        await loadCategories();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        saveBtn.disabled = false;
    }
}

async function handleConfirmDelete() {
    if (!deletingCategoryId) return;
    const btn = document.getElementById("confirmDeleteBtn");
    btn.disabled = true;
    try {
        await NoteTask.request(`/api/categories/${deletingCategoryId}`, { method: "DELETE" });
        NoteTask.showToast("Kategori berhasil dihapus.");
        closeDeleteModal();
        await loadCategories();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        btn.disabled = false;
    }
}
