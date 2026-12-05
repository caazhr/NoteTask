# NoteTask

**NoteTask** adalah aplikasi web manajemen tugas yang dirancang untuk membantu mahasiswa mencatat, mengelompokkan, memantau progres, dan mengatur tenggat waktu (*deadline*) tugas kuliah, organisasi, proyek, maupun kegiatan pribadi secara lebih terorganisir.

Program ini dikembangkan untuk memenuhi Tugas 11 dan Tugas 12 mata kuliah **Komputasi Awan dan Terdistribusi**.

## Deskripsi Aplikasi

NoteTask menyediakan fitur pengelolaan tugas yang memungkinkan pengguna membuat akun, masuk ke aplikasi, mengatur kategori tugas, mencatat tugas, memantau progres pengerjaan, serta melihat jadwal deadline melalui kalender.

Aplikasi ini menggunakan arsitektur frontend dan backend yang saling berkomunikasi melalui HTTP REST API dengan format pertukaran data JSON. Data aplikasi disimpan menggunakan database MySQL.

## Teknologi yang Digunakan

| Komponen | Teknologi |
|---|---|
| Frontend | HTML5, CSS3, JavaScript |
| Backend | Java |
| HTTP Server | `com.sun.net.httpserver.HttpServer` |
| Komunikasi | HTTP REST API |
| Format Data | JSON |
| Database | MySQL |
| Koneksi Database | JDBC |
| Database Driver | MySQL Connector/J |
| Frontend Hosting | Vercel |
| Backend Hosting | Railway |
| Database Hosting | Railway |

## Fitur Aplikasi

### 1. Register (Pendaftaran Akun)
- Membuat akun baru menggunakan nama lengkap, username, email, password, dan konfirmasi password.
- Validasi data pendaftaran pada frontend dan backend.
- Pemeriksaan keunikan username dan email.
- Password disimpan dalam bentuk hash.

### 2. Login dan Session
- Pengguna dapat masuk menggunakan username atau email dan password.
- Verifikasi akun dilakukan melalui backend dan database MySQL.
- Pengelolaan session menggunakan token autentikasi.

### 3. Dashboard
- Menampilkan ringkasan jumlah seluruh tugas.
- Menampilkan jumlah tugas yang belum dikerjakan, sedang dikerjakan, dan sudah selesai.
- Menampilkan daftar tugas terbaru.
- Menampilkan tugas dengan deadline terdekat.

### 4. Manajemen Kategori
- Menambahkan kategori tugas.
- Melihat daftar kategori.
- Mengubah nama kategori.
- Menghapus kategori.
- Setiap kategori terhubung dengan akun pengguna masing-masing.

Contoh kategori: Kuliah, Organisasi, Pribadi, dan Proyek.

### 5. Manajemen Tugas
- Menambahkan tugas baru.
- Melihat daftar tugas dalam bentuk tabel.
- Mengedit informasi tugas.
- Menghapus tugas.
- Mengubah status pengerjaan tugas.
- Memilih kategori dan menentukan deadline.
- Mencari tugas berdasarkan judul.
- Memfilter tugas berdasarkan kategori dan status.

Status tugas terdiri dari:
- Belum Dikerjakan
- Sedang Dikerjakan
- Selesai

### 6. Kalender Tugas
- Menampilkan kalender bulanan secara interaktif.
- Melihat deadline tugas berdasarkan tanggal.
- Mencari tugas melalui kalender.
- Menandai tugas sebagai selesai.
- Menambahkan tugas langsung melalui tanggal yang dipilih.

### 7. Pengaturan Akun
- Melihat informasi profil pengguna.
- Memperbarui nama lengkap.
- Mengubah username dan email.
- Mengubah password akun.

### 8. Logout
- Mengakhiri session pengguna.
- Menghapus informasi autentikasi lokal.
- Mengarahkan pengguna kembali ke halaman login.

### 9. Profil Anggota Kelompok
- Menampilkan halaman yang berisi profil seluruh anggota kelompok.
- Menyediakan informasi anggota sebagai bagian dari kebutuhan Tugas 12.

## Keamanan Aplikasi

Beberapa mekanisme keamanan yang diterapkan pada aplikasi NoteTask meliputi:

- **Password Hashing:** Menggunakan `PBKDF2WithHmacSHA256` dengan salt acak untuk menyimpan password.
- **PreparedStatement:** Digunakan pada operasi database untuk membantu mencegah SQL Injection.
- **Session Management:** Menggunakan token autentikasi untuk mengelola sesi pengguna.
- **Data Ownership:** Setiap operasi pengelolaan kategori dan tugas memeriksa kepemilikan data berdasarkan akun pengguna.
- **CORS:** Mengatur akses komunikasi antara frontend dan backend yang di-hosting pada domain berbeda.

## Arsitektur dan Deployment

Aplikasi NoteTask menggunakan layanan Platform as a Service (PaaS) untuk melakukan deployment agar aplikasi dapat diakses melalui internet.

Pembagian layanan deployment:

| Komponen | Platform | Fungsi |
|---|---|---|
| Frontend | Vercel | Meng-hosting tampilan antarmuka aplikasi. |
| Backend | Railway | Menjalankan server Java dan menyediakan layanan REST API. |
| Database | Railway | Menyimpan data pengguna, kategori, dan tugas menggunakan MySQL. |

### Alur Komunikasi Aplikasi

1. Pengguna mengakses aplikasi melalui website yang di-hosting di Vercel.
2. Frontend mengirimkan request HTTP ke backend melalui REST API.
3. Backend Java menerima dan memproses request dari frontend.
4. Backend berkomunikasi dengan database MySQL melalui JDBC.
5. Database mengirimkan hasil pengolahan data kepada backend.
6. Backend mengirimkan response dalam format JSON kepada frontend untuk ditampilkan kepada pengguna.

### Link Deployment

- **Website NoteTask:** https://notetask-frontend.vercel.app
- **Backend API:** https://notetask-production.up.railway.app
- **API Health Check:** https://notetask-production.up.railway.app/api/health

## Struktur Folder

Struktur utama proyek NoteTask:

```text
NoteTask/
│
├── backend/
│   ├── src/
│   │   ├── Main.java
│   │   ├── DatabaseConnection.java
│   │   ├── AuthController.java
│   │   ├── UserController.java
│   │   ├── CategoryController.java
│   │   ├── TaskController.java
│   │   └── ...
│   │
│   ├── lib/
│   │   └── mysql-connector-j.jar
│   │
│   └── Dockerfile
│
├── database/
│   └── notetask.sql
│
├── frontend/
│   ├── css/
│   ├── js/
│   ├── index.html
│   ├── login.html
│   ├── register.html
│   ├── dashboard.html
│   ├── categories.html
│   ├── tasks.html
│   ├── calendar.html
│   └── ...
│
├── .gitignore
├── .env.example
└── README.md
```

*Catatan: Struktur di atas merupakan gambaran umum. Nama file dan folder dapat disesuaikan dengan struktur proyek terbaru.*

## Database

NoteTask menggunakan MySQL sebagai sistem manajemen basis data.

Database menyimpan informasi utama aplikasi, yaitu:
- **Users:** Menyimpan informasi akun pengguna.
- **Categories:** Menyimpan kategori tugas milik pengguna.
- **Tasks:** Menyimpan informasi tugas, status pengerjaan, kategori, dan deadline.

Koneksi antara backend Java dan MySQL dilakukan menggunakan JDBC dengan bantuan MySQL Connector/J.

## Penutup

NoteTask dikembangkan sebagai aplikasi web untuk membantu mahasiswa mengelola tugas secara lebih terstruktur. Dengan adanya fitur kategori, pengelolaan tugas, kalender, dan pemantauan progres, pengguna dapat mengatur aktivitas akademik maupun pribadi dengan lebih mudah.

Aplikasi ini juga menerapkan konsep komputasi awan melalui deployment frontend, backend, dan database menggunakan layanan PaaS, sehingga aplikasi dapat diakses melalui internet.
