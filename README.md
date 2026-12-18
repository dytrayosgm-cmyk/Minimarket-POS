# Minimarket POS

Aplikasi kasir desktop berbasis **Java Swing** dan **MySQL** untuk transaksi penjualan serta manajemen stok minimarket atau toko ATK.

## Fitur utama

### Transaksi kasir

- Keranjang belanja dengan kalkulasi subtotal dan grand total otomatis.
- Validasi stok agar jumlah transaksi tidak melebihi stok fisik.
- Pencarian barang berdasarkan ID atau nama, dapat digunakan bersama barcode scanner.
- Struk transaksi HTML yang dapat dicetak, termasuk untuk thermal printer.

### Manajemen stok

- CRUD data barang dengan logika *upsert*.
- *Live search* pada tabel stok menggunakan regex filter.
- Pengecekan ketersediaan ID barang sebelum penyimpanan.
- Export laporan stok ke CSV UTF-8 dengan BOM agar rapi dibuka di Microsoft Excel.

## Teknologi

- Java (JDK 8+), Java Swing, Nimbus Look and Feel
- MySQL/MariaDB
- MySQL Connector/J melalui JDBC
- NetBeans/Ant (`build.xml`)

## Menjalankan secara lokal

### Prasyarat

- JDK 8 atau lebih baru
- MySQL atau MariaDB
- MySQL Connector/J
- NetBeans (disarankan, karena proyek memakai struktur dan form NetBeans)

### Langkah

1. Clone repository:

   ```bash
   git clone https://github.com/dytrayosgm-cmyk/Minimarket-POS.git
   cd Minimarket-POS
   ```

2. Buat database lokal, lalu import `db_kasir.sql` ke database tersebut.
3. Sesuaikan URL database, username, dan password lokal pada `src/koneksi/koneksi.java`.
4. Tambahkan file JAR MySQL Connector/J ke libraries/classpath proyek.
5. Buka proyek di NetBeans dan jalankan main class `kasir.sistem_kasir`.

> Konfigurasi database saat ini masih ditulis langsung di kode untuk kebutuhan lokal. Jangan gunakan kredensial produksi pada file tersebut.

## Struktur proyek

```text
src/
├── kasir/
│   ├── sistem_kasir.java   # Antarmuka dan logika kasir/stok
│   └── sistem_kasir.form   # Form NetBeans
└── koneksi/
    └── koneksi.java        # Koneksi JDBC ke MySQL
db_kasir.sql                # Skema tabel barang dan transaksi
build.xml                   # Konfigurasi build Ant/NetBeans
```
