/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package kasir;

import koneksi.koneksi;

import java.awt.Desktop;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Form utama aplikasi kasir — Operator Kasir.
 * Tab Transaksi : input keranjang belanja, bayar, cetak struk.
 * Tab Stok Barang : CRUD data barang (Upsert logic), ekspor CSV.
 *
 * @author riyadh,Dytra,Fathir dan Aini
 */
public class sistem_kasir extends javax.swing.JFrame {

    // =========================================================================
    //  FIELD STATIS
    // =========================================================================

    private static final java.util.logging.Logger LOGGER =
            java.util.logging.Logger.getLogger(sistem_kasir.class.getName());

    /** Format angka Rupiah: 1500000 → "1.500.000" */
    private static final NumberFormat RUPIAH_FMT =
            NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"));

    private static final DateTimeFormatter STRUK_DT_FMT =
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");

    // =========================================================================
    //  FIELD INSTANCE
    // =========================================================================

    /** Sorter untuk fitur live-search di tab Stok Barang. */
    private TableRowSorter<DefaultTableModel> stokSorter;
    /** Snapshot untuk Memori sementara dari keranjang */
    private java.util.List<Object[]> snapshotKeranjang = new java.util.ArrayList<>();

    // =========================================================================
    //  KONSTRUKTOR
    // =========================================================================

    public sistem_kasir() {
        initComponents();
        setupUI();
        muatKomboBarang();
        muatTabelStok();
        pasangListenerCariStok();
        pasangListenerCariTransaksi();
    }

    // =========================================================================
    //  ─── SETUP & INISIALISASI UI ─────────────────────────────────────────────
    // =========================================================================

    /**
     * Inisialisasi model tabel, mode read-only, dan placeholder field.
     * Dipanggil sekali setelah initComponents().
     */
    private void setupUI() {

        // ── Tab Transaksi: model tabel keranjang ──────────────────────────────
        DefaultTableModel modelKeranjang = new DefaultTableModel(
                new String[]{"ID", "Nama Produk", "Harga Satuan", "Jumlah", "Total"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        tabelKeranjang.setModel(modelKeranjang);
        tabelKeranjang.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);

        // Field yang hanya boleh dibaca (auto-fill atau summary)
        jTextField1.setEditable(false); // Harga Satuan (auto-fill dari DB)
        jTextField2.setEditable(false); // Total Item
        jTextField5.setEditable(false); // Total Bayar
        jTextArea1.setEditable(false);  // Ringkasan keranjang

        // Placeholder: kolom cari barang di tab Transaksi
        jTextField3.setText("Cari barang atau scan barcode...");
        jTextField3.setForeground(new java.awt.Color(153, 153, 153));
        
        // Placeholder: kolom jumlah di tab Transaksi
        pasangPlaceholder(txtJumlah, "Masukkan Jumlah barang disini....");

        // ── Tab Stok Barang: model tabel stok ────────────────────────────────
        DefaultTableModel modelStok = new DefaultTableModel(
                new String[]{"ID", "Nama Produk", "Harga Satuan", "Jumlah Stok"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        tabelKeranjang1.setModel(modelStok);

        stokSorter = new TableRowSorter<>(modelStok);
        tabelKeranjang1.setRowSorter(stokSorter);

        // Placeholder: field cari barang di tab Stok
        jTextField4.setText("Cari ID, Nama Barang...");
        jTextField4.setForeground(new java.awt.Color(153, 153, 153));

        // Placeholder pada Form Data Barang
        pasangPlaceholder(jTextField6, "Masukkan ID Barang");
        pasangPlaceholder(jTextField7, "Masukkan nama produk disini...");
        pasangPlaceholder(jTextField8, "Masukkan harga satuan produk disini...");
        pasangPlaceholder(jTextField9, "Masukkan Jumlah stok disini...");
    }

    /**
     * Pasang perilaku placeholder pada sebuah JTextField.
     * Teks placeholder tampil abu-abu; hilang saat fokus masuk &
     * dikembalikan bila field dikosongkan.
     */
    private void pasangPlaceholder(javax.swing.JTextField field, String placeholder) {
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (field.getText().equals(placeholder)) {
                    field.setText("");
                    field.setForeground(java.awt.Color.BLACK);
                }
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (field.getText().trim().isEmpty()) {
                    field.setText(placeholder);
                    field.setForeground(new java.awt.Color(153, 153, 153));
                }
            }
        });
    }

    // =========================================================================
    //  ─── HELPER: KONEKSI & RESOURCE JDBC ────────────────────────────────────
    // =========================================================================

    /** Mendelegasikan koneksi ke class koneksi.koneksi. */
    private Connection koneksiDatabase() {
        return koneksi.getConnection();
    }

    /**
     * Tutup resource JDBC secara aman (null-safe, exception di-swallow).
     * Digunakan pada blok finally yang TIDAK memakai try-with-resources.
     */
    private void tutupResource(ResultSet rs, Statement st, Connection conn) {
        try { if (rs   != null) rs.close();   } catch (SQLException ignored) {}
        try { if (st   != null) st.close();   } catch (SQLException ignored) {}
        try { if (conn != null) conn.close();  } catch (SQLException ignored) {}
    }

    // =========================================================================
    //  ─── HELPER: HITUNG TOTAL BELANJA ────────────────────────────────────────
    // =========================================================================

    /**
     * Iterasi seluruh baris tabelKeranjang, akumulasi jumlah item dan
     * grand total, lalu perbarui jTextField2 (Total Item), jTextField5
     * (Total Bayar), dan jTextArea1 (ringkasan).
     */
    private void hitungTotalBelanja() {
        DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();
        long   grandTotal  = 0;
        int    totalItem   = 0;
        StringBuilder sb   = new StringBuilder("=== DAFTAR BELANJA ===\n");

        for (int i = 0; i < model.getRowCount(); i++) {
            String nama   = model.getValueAt(i, 1).toString();
            int    jumlah = Integer.parseInt(model.getValueAt(i, 3).toString());
            long   total  = Long.parseLong(model.getValueAt(i, 4).toString());

            grandTotal += total;
            totalItem  += jumlah;
            sb.append("- ").append(nama)
              .append(" (x").append(jumlah).append(") = Rp ")
              .append(RUPIAH_FMT.format(total)).append("\n");
        }

        jTextField2.setText(String.valueOf(totalItem));
        jTextField5.setText(String.valueOf(grandTotal));
        jTextArea1.setText(sb.toString());
    }

    // =========================================================================
    //  ─── TAB TRANSAKSI: MUAT DATA ────────────────────────────────────────────
    // =========================================================================

    /** Isi cboNamaProduk dari tabel barang MySQL. */
    private void muatKomboBarang() {
        Connection conn = null;
        Statement  st   = null;
        ResultSet  rs   = null;
        try {
            conn = koneksiDatabase();
            if (conn == null) return;

            cboNamaProduk.removeAllItems();
            cboNamaProduk.addItem("(Pilih item disini)");

            st = conn.createStatement();
            rs = st.executeQuery("SELECT nama_produk FROM barang ORDER BY nama_produk");
            while (rs.next()) {
                cboNamaProduk.addItem(rs.getString("nama_produk"));
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal memuat data barang ke ComboBox: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            tutupResource(rs, st, conn);
        }
    }

    // =========================================================================
    //  ─── TAB TRANSAKSI: EVENT HANDLERS ───────────────────────────────────────
    // =========================================================================

    /**
     * Auto-fill jTextField1 (Harga Satuan) setiap kali pilihan ComboBox
     * berubah. Mengambil harga_satuan dari MySQL berdasarkan nama_produk.
     */
    private void cboNamaProdukActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_cboNamaProdukActionPerformed
        String dipilih = (String) cboNamaProduk.getSelectedItem();
        if (dipilih == null || dipilih.equals("(Pilih item disini)")) {
            jTextField1.setText("");
            return;
        }

        try (Connection conn = koneksiDatabase();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT harga_satuan FROM barang WHERE nama_produk = ?")) {

            ps.setString(1, dipilih);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    jTextField1.setText(String.valueOf(rs.getInt("harga_satuan")));
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal mengambil harga: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_cboNamaProdukActionPerformed

    /**
     * Pasang listener pada jTextField3 (search/barcode).
     * ENTER → cariDanPilihBarang(); placeholder dihapus saat fokus.
     */
    private void pasangListenerCariTransaksi() {
        jTextField3.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (jTextField3.getText().equals("Cari barang atau scan barcode...")) {
                    jTextField3.setText("");
                    jTextField3.setForeground(java.awt.Color.BLACK);
                }
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (jTextField3.getText().trim().isEmpty()) {
                    jTextField3.setText("Cari barang atau scan barcode...");
                    jTextField3.setForeground(new java.awt.Color(153, 153, 153));
                }
            }
        });

        // Tekan ENTER → cari & pilih otomatis di ComboBox
        jTextField3.addActionListener(e -> cariDanPilihBarang());
    }

    /**
     * Cari barang berdasarkan ID (angka) atau nama (teks LIKE).
     * Bila ditemukan, pilih otomatis di ComboBox dan isi harga.
     */
    private void cariDanPilihBarang() {
        String input = jTextField3.getText().trim();
        if (input.isEmpty() || input.equals("Cari barang atau scan barcode...")) return;

        String sql;
        boolean cariById = input.matches("\\d+");
        if (cariById) {
            sql = "SELECT nama_produk, harga_satuan FROM barang WHERE id = ?";
        } else {
            sql = "SELECT nama_produk, harga_satuan FROM barang WHERE nama_produk LIKE ? LIMIT 1";
            input = "%" + input + "%";
        }

        try (Connection conn = koneksiDatabase();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, input);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String nama  = rs.getString("nama_produk");
                    int    harga = rs.getInt("harga_satuan");
                    cboNamaProduk.setSelectedItem(nama);
                    jTextField1.setText(String.valueOf(harga));
                    jTextField3.setText("");
                    txtJumlah.requestFocus();
                } else {
                    JOptionPane.showMessageDialog(this,
                        "Barang tidak ditemukan di database!",
                        "Tidak Ditemukan", JOptionPane.WARNING_MESSAGE);
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal mencari barang: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Tombol "+ Tambah ke Keranjang".
     * Validasi stok, cegah duplikat baris (jumlah dijumlahkan), update total.
     */
    private void btnTambahActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnTambahActionPerformed
        if (cboNamaProduk.getSelectedIndex() == 0 || jTextField1.getText().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Pilih produk terlebih dahulu!");
            return;
        }

        String inputJumlah = txtJumlah.getText().trim();
        if (inputJumlah.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Masukkan jumlah kuantitas barang!");
            return;
        }

        try {
            String namaProduk  = cboNamaProduk.getSelectedItem().toString();
            int    hargaSatuan = Integer.parseInt(jTextField1.getText());
            int    jumlah      = Integer.parseInt(inputJumlah);

            if (jumlah <= 0) {
                JOptionPane.showMessageDialog(this, "Jumlah barang minimal 1!");
                return;
            }

            int stokTersedia = ambilStok(namaProduk);
            if (jumlah > stokTersedia) {
                JOptionPane.showMessageDialog(this,
                    "Stok " + namaProduk + " hanya tersisa " + stokTersedia + " unit!",
                    "Stok Tidak Cukup", JOptionPane.WARNING_MESSAGE);
                return;
            }

            long totalHarga = (long) hargaSatuan * jumlah;
            DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();

            // Cek duplikat: tambah jumlah pada baris yang sudah ada
            for (int i = 0; i < model.getRowCount(); i++) {
                if (model.getValueAt(i, 1).toString().equals(namaProduk)) {
                    int jumlahLama = Integer.parseInt(model.getValueAt(i, 3).toString());
                    int jumlahBaru = jumlahLama + jumlah;

                    if (jumlahBaru > stokTersedia) {
                        JOptionPane.showMessageDialog(this,
                            "Total " + namaProduk + " di keranjang melebihi stok (" + stokTersedia + ")!",
                            "Stok Tidak Cukup", JOptionPane.WARNING_MESSAGE);
                        return;
                    }

                    model.setValueAt(jumlahBaru,                    i, 3);
                    model.setValueAt((long) hargaSatuan * jumlahBaru, i, 4);
                    hitungTotalBelanja();
                    resetFormInput();
                    return;
                }
            }

            // Baris baru — kolom "ID" diisi nomor urut
            int noBaris = model.getRowCount() + 1;
            model.addRow(new Object[]{noBaris, namaProduk, hargaSatuan, jumlah, totalHarga});
            hitungTotalBelanja();
            resetFormInput();

        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Input jumlah harus berupa angka bulat!");
        }
    }//GEN-LAST:event_btnTambahActionPerformed

    /** Ambil nilai stok dari MySQL berdasarkan nama_produk. */
    private int ambilStok(String namaProduk) {
        int stok = 0;
        try (Connection conn = koneksiDatabase();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT stok FROM barang WHERE nama_produk = ?")) {

            ps.setString(1, namaProduk);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) stok = rs.getInt("stok");
            }
        } catch (SQLException e) {
            LOGGER.warning("Gagal ambil stok: " + e.getMessage());
        }
        return stok;
    }

    /** Reset input form transaksi ke kondisi awal. */
    private void resetFormInput() {
        cboNamaProduk.setSelectedIndex(0);
        jTextField1.setText("");
        txtJumlah.setText("");
    }

    /**
     * Klik baris tabelKeranjang → isi ComboBox, Harga Satuan,
     * dan field Jumlah sesuai baris yang dipilih.
     */
    private void tabelKeranjangMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tabelKeranjangMouseClicked
        int row = tabelKeranjang.getSelectedRow();
        if (row >= 0) {
            DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();
            cboNamaProduk.setSelectedItem(model.getValueAt(row, 1).toString());
            jTextField1.setText(model.getValueAt(row, 2).toString());
            txtJumlah.setText(model.getValueAt(row, 3).toString());
        }
    }//GEN-LAST:event_tabelKeranjangMouseClicked

    /**
     * Tombol "Hapus Item" — hapus baris terpilih dari tabelKeranjang,
     * renomor kolom "ID", lalu perbarui total.
     */
    private void btnHapusItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnHapusItemActionPerformed
        DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();
        int selectedRow = tabelKeranjang.getSelectedRow();

        if (selectedRow >= 0) {
            int konfirm = JOptionPane.showConfirmDialog(this,
                "Hapus item \"" + model.getValueAt(selectedRow, 1) + "\" dari keranjang?",
                "Konfirmasi Hapus", JOptionPane.YES_NO_OPTION);
            if (konfirm == JOptionPane.YES_OPTION) {
                model.removeRow(selectedRow);
                // Renomor ulang kolom "ID" (nomor urut)
                for (int i = 0; i < model.getRowCount(); i++) {
                    model.setValueAt(i + 1, i, 0);
                }
                hitungTotalBelanja();
                resetFormInput();
            }
        } else {
            JOptionPane.showMessageDialog(this,
                "Pilih satu baris pada tabel keranjang yang ingin dihapus!");
        }
    }//GEN-LAST:event_btnHapusItemActionPerformed

    /**
     * Tombol "Edit Jumlah" — perbarui jumlah item baris terpilih
     * dengan nilai yang diketik di txtJumlah.
     */
    private void btnEditActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnEditActionPerformed
        int selectedRow = tabelKeranjang.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this,
                "Pilih satu baris pada tabel keranjang yang ingin diedit!");
            return;
        }

        String inputJumlah = txtJumlah.getText().trim();
        if (inputJumlah.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "Masukkan jumlah yang baru di field Jumlah!");
            return;
        }

        try {
            int hargaSatuan = Integer.parseInt(jTextField1.getText());
            int jumlahBaru  = Integer.parseInt(inputJumlah);

            if (jumlahBaru <= 0) {
                JOptionPane.showMessageDialog(this, "Jumlah minimal 1!");
                return;
            }

            DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();
            String namaProduk  = model.getValueAt(selectedRow, 1).toString();
            int    stokTersedia = ambilStok(namaProduk);

            if (jumlahBaru > stokTersedia) {
                JOptionPane.showMessageDialog(this,
                    "Stok " + namaProduk + " hanya " + stokTersedia + " unit!",
                    "Stok Tidak Cukup", JOptionPane.WARNING_MESSAGE);
                return;
            }

            model.setValueAt(jumlahBaru,                        selectedRow, 3);
            model.setValueAt((long) hargaSatuan * jumlahBaru,   selectedRow, 4);
            hitungTotalBelanja();
            tabelKeranjang.clearSelection();
            resetFormInput();
            JOptionPane.showMessageDialog(this, "Jumlah item berhasil diperbarui!");

        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Input jumlah harus berupa angka!");
        }
    }//GEN-LAST:event_btnEditActionPerformed

    /**
     * Tombol "Bayar" (jButton3) — simpan semua item ke tabel transaksi,
     * kurangi stok barang, lalu kosongkan keranjang.
     */
    private void jButton3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton3ActionPerformed
        DefaultTableModel model = (DefaultTableModel) tabelKeranjang.getModel();

        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this,
                "Keranjang belanja kosong! Tidak ada transaksi untuk diproses.");
            return;
        }

        // Konfirmasi sebelum memproses pembayaran
        long totalBayarNow;
        try {
            totalBayarNow = Long.parseLong(jTextField5.getText());
        } catch (NumberFormatException ex) {
            totalBayarNow = 0L;
        }

        int konfirm = JOptionPane.showConfirmDialog(this,
            "Total Bayar: Rp " + RUPIAH_FMT.format(totalBayarNow)
            + "\nProses pembayaran?",
            "Konfirmasi Bayar", JOptionPane.YES_NO_OPTION);
        if (konfirm != JOptionPane.YES_OPTION) return;

        Connection conn = null;
        try {
            conn = koneksiDatabase();
            if (conn == null) return;

            conn.setAutoCommit(false); // mulai transaksi atomik

            String namaRingkasan = model.getValueAt(0, 1).toString();
            if (model.getRowCount() > 1) {
                namaRingkasan += " + " + (model.getRowCount() - 1) + " item lainnya";
            }
            int jumlahTotalItem = 0;
            for (int i = 0; i < model.getRowCount(); i++) {
                jumlahTotalItem += Integer.parseInt(model.getValueAt(i, 3).toString());
            }
            int hargaSatuanHeader = Integer.parseInt(model.getValueAt(0, 2).toString());

            final String sqlTrx =
                "INSERT INTO transaksi "
                + "(nama_produk, harga_satuan, jumlah, total_harga, tanggal) "
                + "VALUES (?, ?, ?, ?, NOW())";
            final String sqlIdBarang =
                "SELECT id FROM barang WHERE nama_produk = ?";
            final String sqlDetail =
                "INSERT INTO detail_transaksi "
                + "(id_transaksi, id, harga_satuan, jumlah, subtotal) "
                + "VALUES (?, ?, ?, ?, ?)";
            final String sqlStok =
                "UPDATE barang SET stok = stok - ? WHERE nama_produk = ?";

            long idTransaksiBaru;

            // 1a. Insert header transaksi, ambil id_transaksi auto-generated
            try (PreparedStatement psTrx = conn.prepareStatement(sqlTrx,
                    Statement.RETURN_GENERATED_KEYS)) {
                psTrx.setString(1, namaRingkasan);
                psTrx.setInt(2,    hargaSatuanHeader);
                psTrx.setInt(3,    jumlahTotalItem);
                psTrx.setLong(4,   totalBayarNow);
                psTrx.executeUpdate();

                try (ResultSet rsKey = psTrx.getGeneratedKeys()) {
                    if (rsKey.next()) {
                        idTransaksiBaru = rsKey.getLong(1);
                    } else {
                        throw new SQLException("Gagal mengambil id_transaksi yang baru dibuat.");
                    }
                }
            }

            // 1b. Insert rincian item ke detail_transaksi & kurangi stok
            try (PreparedStatement psIdBarang = conn.prepareStatement(sqlIdBarang);
                 PreparedStatement psDetail   = conn.prepareStatement(sqlDetail);
                 PreparedStatement psStok     = conn.prepareStatement(sqlStok)) {

                for (int i = 0; i < model.getRowCount(); i++) {
                    String namaProduk  = model.getValueAt(i, 1).toString();
                    int    hargaSatuan = Integer.parseInt(model.getValueAt(i, 2).toString());
                    int    jumlah      = Integer.parseInt(model.getValueAt(i, 3).toString());
                    long   subtotal    = Long.parseLong(model.getValueAt(i, 4).toString());

                    // Lookup id barang (FK detail_transaksi.id → barang.id)
                    int idBarang;
                    psIdBarang.setString(1, namaProduk);
                    try (ResultSet rsId = psIdBarang.executeQuery()) {
                        if (!rsId.next()) {
                            throw new SQLException(
                                "Barang \"" + namaProduk + "\" tidak ditemukan di tabel barang.");
                        }
                        idBarang = rsId.getInt("id");
                    }

                    psDetail.setLong(1, idTransaksiBaru);
                    psDetail.setInt(2,  idBarang);
                    psDetail.setInt(3,  hargaSatuan);
                    psDetail.setInt(4,  jumlah);
                    psDetail.setLong(5, subtotal);
                    psDetail.addBatch();

                    psStok.setInt(1,    jumlah);
                    psStok.setString(2, namaProduk);
                    psStok.addBatch();
                }

                psDetail.executeBatch();
                psStok.executeBatch();
            }

          conn.commit(); // semua berhasil → commit

            // 1. Simpan data belanja ke snapshot sebelum keranjang dikosongkan
            snapshotKeranjang.clear();
            for (int i = 0; i < model.getRowCount(); i++) {
                snapshotKeranjang.add(new Object[]{
                    model.getValueAt(i, 1), // Nama Produk
                    model.getValueAt(i, 2), // Harga Satuan
                    model.getValueAt(i, 3), // Jumlah
                    model.getValueAt(i, 4)  // Total
                });
            }

            // 2. Bersihkan keranjang dan reset form
            model.setRowCount(0);
            jTextField1.setText("");
            jTextField2.setText("");
            jTextField5.setText("");
            txtJumlah.setText("");
            jTextArea1.setText("");
            cboNamaProduk.setSelectedIndex(0);
            muatTabelStok(); // refresh tab Stok

            // 3. Tampilkan dialog sukses dengan tombol cetak
            tampilkanDialogSukses(totalBayarNow);

        } catch (SQLException e) {
            try { if (conn != null) conn.rollback(); } catch (SQLException ignored) {}
            JOptionPane.showMessageDialog(this,
                "Transaksi GAGAL! Perubahan dibatalkan.\nError: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            tutupResource(null, null, conn);
        }
    }//GEN-LAST:event_jButton3ActionPerformed

    /** Muat ulang seluruh data barang dari MySQL ke tabelKeranjang1. */
    private void muatTabelStok() {
        Connection conn = null;
        Statement  st   = null;
        ResultSet  rs   = null;
        try {
            conn = koneksiDatabase();
            if (conn == null) return;

            DefaultTableModel model = (DefaultTableModel) tabelKeranjang1.getModel();
            model.setRowCount(0); // kosongkan dulu

            st = conn.createStatement();
            rs = st.executeQuery(
                "SELECT id, nama_produk, harga_satuan, stok FROM barang ORDER BY id");
            while (rs.next()) {
                model.addRow(new Object[]{
                    rs.getInt("id"),
                    rs.getString("nama_produk"),
                    rs.getInt("harga_satuan"),
                    rs.getInt("stok")
                });
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal memuat data stok: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        } finally {
            tutupResource(rs, st, conn);
        }
    }

    // =========================================================================
    //  ─── TAB STOK BARANG: LIVE-SEARCH ────────────────────────────────────────
    // =========================================================================

    /**
     * Pasang DocumentListener pada jTextField4 agar tabelKeranjang1
     * difilter real-time setiap kali pengguna mengetik.
     */
    private void pasangListenerCariStok() {
        jTextField4.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                if (jTextField4.getText().equals("Cari ID, Nama Barang...")) {
                    jTextField4.setText("");
                    jTextField4.setForeground(java.awt.Color.BLACK);
                }
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                if (jTextField4.getText().trim().isEmpty()) {
                    jTextField4.setText("Cari ID, Nama Barang...");
                    jTextField4.setForeground(new java.awt.Color(153, 153, 153));
                    stokSorter.setRowFilter(null);
                }
            }
        });

        jTextField4.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e)  { filterTabelStok(); }
            @Override public void removeUpdate(DocumentEvent e)  { filterTabelStok(); }
            @Override public void changedUpdate(DocumentEvent e) { filterTabelStok(); }
        });
    }
/**
     * Method untuk memfilter tabel stok secara real-time berdasarkan input pencarian.
     * Menggunakan Regex untuk mencari ID atau Nama Produk.
     */
    private void filterTabelStok() {
        String teksCari = jTextField4.getText().trim();
        if (teksCari.isEmpty() || teksCari.equals("Cari ID, Nama Barang...")) {
            stokSorter.setRowFilter(null);
        } else {
            // Filter tabel berdasarkan teks (case-insensitive) pada kolom 0 (ID) atau kolom 1 (Nama)
            stokSorter.setRowFilter(RowFilter.regexFilter("(?i)" + teksCari, 0, 1));
        }
    }
// =========================================================================
    //  ─── FITUR CETAK STRUK ──────────────────────────────────────────────────
    // =========================================================================

    /** Tampilkan popup sukses dengan opsi cetak struk */
    private void tampilkanDialogSukses(long totalBayar) {
        Object[] options = {"Tutup", "🖨 Cetak Struk"};
        
        int pilihan = JOptionPane.showOptionDialog(this,
            "✅ TRANSAKSI BERHASIL!\n"
            + "─────────────────────────────\n"
            + "Total Dibayar : Rp " + RUPIAH_FMT.format(totalBayar) + "\n"
            + "Data tersimpan ke database MySQL.\n"
            + "Stok barang telah diperbarui.",
            "Sukses",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.INFORMATION_MESSAGE,
            null, 
            options, 
            options[0]); // default tombol yang disorot

        // Jika user mengklik "Cetak Struk" (index 1)
        if (pilihan == 1) {
            cetakStruk(totalBayar);
        }
    }

   /** Logika untuk membuat file struk format HTML dan membukanya di Browser + Auto Print */
    private void cetakStruk(long totalBayar) {
        // Mengubah ekstensi menjadi .html
        File file = new File("struk_transaksi.html");
        
        try (PrintWriter pw = new PrintWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            pw.println("<!DOCTYPE html>");
            pw.println("<html>");
            pw.println("<head>");
            pw.println("<meta charset='UTF-8'>");
            pw.println("<title>Cetak Struk Transaksi</title>");
            pw.println("<style>");
            // Styling khusus struk belanja (Thermal Printer Style 58mm/80mm)
            pw.println("  body { font-family: 'Courier New', Courier, monospace; width: 300px; margin: 0 auto; padding: 10px; color: #000; background-color: #fff; }");
            pw.println("  .header { text-align: center; margin-bottom: 8px; }");
            pw.println("  .header h2 { margin: 0; font-size: 16px; font-weight: bold; }");
            pw.println("  .header p { margin: 2px 0; font-size: 11px; }");
            pw.println("  .divider { border-top: 1px dashed #000; margin: 6px 0; }");
            pw.println("  table { width: 100%; border-collapse: collapse; font-size: 12px; }");
            pw.println("  td { padding: 3px 0; vertical-align: top; }");
            pw.println("  .text-right { text-align: right; }");
            pw.println("  .total-row { font-weight: bold; font-size: 13px; }");
            pw.println("  .footer { text-align: center; margin-top: 15px; font-size: 10px; line-height: 1.3; }");
            // Menyembunyikan tombol cetak saat kertas/PDF dicetak
            pw.println("  @media print { .no-print { display: none; } body { width: 100%; padding: 0; margin: 0; } }");
            pw.println("</style>");
            pw.println("</head>");
            pw.println("<body>");
            
            // Tombol manual cadangan (hanya muncul di browser, hilang saat di-PDF/Print)
            pw.println("<div class='no-print' style='text-align:center; margin-bottom:20px;'>");
            pw.println("  <button onclick='window.print()' style='padding:6px 12px; font-weight:bold; cursor:pointer;'>🖨️ Cetak ke PDF / Printer</button>");
            pw.println("</div>");
            
            // Bagian Header Toko
            pw.println("<div class='header'>");
            pw.println("  <h2>MINIMARKET ATK POS</h2>");
            pw.println("  <p>Jl. Raya Kampus UNPAM, South Tangerang</p>");
            pw.println("  <p>Telp: (021) 12345678</p>");
            pw.println("  <p style='font-size: 10px; margin-top:5px;'>Waktu: " + LocalDateTime.now().format(STRUK_DT_FMT) + "</p>");
            pw.println("</div>");
            
            pw.println("<div class='divider'></div>");
            
            // Daftar Item Belanja
            pw.println("<table>");
            for (Object[] item : snapshotKeranjang) {
                String nama  = item[0].toString();
                int harga    = (int) item[1];
                int qty      = (int) item[2];
                long sub     = (long) item[3];
                
                // Baris 1: Nama Produk
                pw.println("  <tr>");
                pw.println("    <td colspan='2' style='word-break: break-all;'>" + nama + "</td>");
                pw.println("  </tr>");
                // Baris 2: Detail Qty x Harga Satuan dan Subtotalnya
                pw.println("  <tr>");
                pw.println("    <td style='padding-left: 10px; color: #333;'>" + qty + " x Rp " + RUPIAH_FMT.format(harga) + "</td>");
                pw.println("    <td class='text-right'>Rp " + RUPIAH_FMT.format(sub) + "</td>");
                pw.println("  </tr>");
            }
            pw.println("</table>");
            
            pw.println("<div class='divider'></div>");
            
            // Bagian Total Pembayaran
            pw.println("<table>");
            pw.println("  <tr class='total-row'>");
            pw.println("    <td>TOTAL NIKMAT :</td>");
            pw.println("    <td class='text-right'>Rp " + RUPIAH_FMT.format(totalBayar) + "</td>");
            pw.println("  </tr>");
            pw.println("</table>");
            
            pw.println("<div class='divider'></div>");
            
            // Bagian Footer / Catatan Kaki
            pw.println("<div class='footer'>");
            pw.println("  <p>*** TERIMA KASIH ***</p>");
            pw.println("  <p>Barang yang sudah dibeli tidak dapat<br>ditukar atau dikembalikan.</p>");
            pw.println("  <p style='margin-top:8px; font-weight:bold;'>Layanan Konsumen: 0812-xxxx-xxxx</p>");
            pw.println("</div>");
            
            // JAVASCRIPT OTOMATIS: Memaksa browser langsung membuka dialog cetak sesaat setelah halaman termuat
            pw.println("<script>");
            pw.println("  window.onload = function() {");
            pw.println("      setTimeout(function() { window.print(); }, 300);");
            pw.println("  };");
            pw.println("</script>");
            
            pw.println("</body>");
            pw.println("</html>");
            
            // Membuka file .html menggunakan default Web Browser komputer (Chrome/Edge/Firefox)
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(file.toURI());
            }
            
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, 
                "Gagal menghasilkan struk HTML: " + e.getMessage(), 
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // =========================================================================
    //  ─── TAB STOK BARANG: EVENT HANDLERS ─────────────────────────────────────
    // =========================================================================

    /**
     * Klik baris tabelKeranjang1 → isi semua field Form Data Barang
     * secara otomatis (termasuk penanganan view-row vs model-row bila difilter).
     */
    private void tabelKeranjang1MouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tabelKeranjang1MouseClicked
        int viewRow = tabelKeranjang1.getSelectedRow();
        if (viewRow < 0) return;

        int modelRow = tabelKeranjang1.convertRowIndexToModel(viewRow);
        DefaultTableModel model = (DefaultTableModel) tabelKeranjang1.getModel();

        jTextField6.setText(model.getValueAt(modelRow, 0).toString());
        jTextField6.setForeground(java.awt.Color.BLACK);

        jTextField7.setText(model.getValueAt(modelRow, 1).toString());
        jTextField7.setForeground(java.awt.Color.BLACK);

        jTextField8.setText(model.getValueAt(modelRow, 2).toString());
        jTextField8.setForeground(java.awt.Color.BLACK);

        jTextField9.setText(model.getValueAt(modelRow, 3).toString());
        jTextField9.setForeground(java.awt.Color.BLACK);
    }//GEN-LAST:event_tabelKeranjang1MouseClicked

    /**
     * Tombol "Cari Barang" (jButton2, tab Stok) — cek apakah ID di
     * jTextField4 (search bar) atau jTextField6 (Form Data Barang)
     * sudah terdaftar, dan tawarkan auto-fill jika ditemukan.
     *
     * Catatan: jButton2 di initComponents terhubung ke handler ini
     * (bukan ke jButton2ActionPerformed). Handler ini adalah
     * implementasi logika "Cari Barang" sesuai desain UI.
     */
    private void jButton2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton2ActionPerformed
        // Baca dari jTextField6 (field ID di Form Data Barang)
        String inputId = jTextField6.getText().trim();

        if (inputId.isEmpty() || inputId.equals("Masukkan ID Barang")) {
            JOptionPane.showMessageDialog(this,
                "Masukkan ID barang yang ingin dicek pada field ID Barang!",
                "Input Kosong", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!inputId.matches("\\d+")) {
            JOptionPane.showMessageDialog(this,
                "ID Barang harus berupa angka! (contoh: 3)",
                "Format Salah", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try (Connection conn = koneksiDatabase();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id, nama_produk, harga_satuan, stok FROM barang WHERE id = ?")) {

            ps.setInt(1, Integer.parseInt(inputId));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String nama  = rs.getString("nama_produk");
                    int    harga = rs.getInt("harga_satuan");
                    int    stok  = rs.getInt("stok");

                    int pilih = JOptionPane.showConfirmDialog(this,
                        "✅ ID [" + inputId + "] SUDAH TERDAFTAR di database.\n"
                        + "─────────────────────────────\n"
                        + "Nama Produk  : " + nama + "\n"
                        + "Harga Satuan : Rp " + RUPIAH_FMT.format(harga) + "\n"
                        + "Stok         : " + stok + " unit\n"
                        + "─────────────────────────────\n"
                        + "Ingin mengisi form dengan data ini?",
                        "ID Ditemukan",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.INFORMATION_MESSAGE);

                    if (pilih == JOptionPane.YES_OPTION) {
                        jTextField6.setText(String.valueOf(rs.getInt("id")));
                        jTextField6.setForeground(java.awt.Color.BLACK);
                        jTextField7.setText(nama);
                        jTextField7.setForeground(java.awt.Color.BLACK);
                        jTextField8.setText(String.valueOf(harga));
                        jTextField8.setForeground(java.awt.Color.BLACK);
                        jTextField9.setText(String.valueOf(stok));
                        jTextField9.setForeground(java.awt.Color.BLACK);
                    }
                } else {
                    JOptionPane.showMessageDialog(this,
                        "❌ ID [" + inputId + "] BELUM TERDAFTAR di database.\n"
                        + "ID ini tersedia dan dapat digunakan untuk barang baru.",
                        "ID Tersedia", JOptionPane.WARNING_MESSAGE);
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal melakukan pengecekan ID: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_jButton2ActionPerformed

    /**
     * Tombol "Cetak Excel" (jButton1, tab Stok) — ekspor tabelKeranjang1
     * ke file CSV (UTF-8 + BOM) yang dapat dibuka di Microsoft Excel.
     */
    private void jButton1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton1ActionPerformed
        DefaultTableModel model = (DefaultTableModel) tabelKeranjang1.getModel();

        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this,
                "Tidak ada data stok untuk diekspor!",
                "Data Kosong", JOptionPane.WARNING_MESSAGE);
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Simpan File CSV");
        chooser.setSelectedFile(new File("stok_barang.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));

        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getAbsolutePath() + ".csv");
        }

        try (FileWriter fw = new FileWriter(file, StandardCharsets.UTF_8)) {
            fw.write('\uFEFF'); // BOM agar Excel bisa baca UTF-8 dengan benar

            int colCount = model.getColumnCount();
            for (int c = 0; c < colCount; c++) {
                fw.write("\"" + model.getColumnName(c) + "\"");
                if (c < colCount - 1) fw.write(",");
            }
            fw.write("\n");

            int rowCount = tabelKeranjang1.getRowCount(); // view rows (respek filter)
            for (int r = 0; r < rowCount; r++) {
                int modelRow = tabelKeranjang1.convertRowIndexToModel(r);
                for (int c = 0; c < colCount; c++) {
                    Object val = model.getValueAt(modelRow, c);
                    fw.write("\"" + (val != null ? val.toString() : "") + "\"");
                    if (c < colCount - 1) fw.write(",");
                }
                fw.write("\n");
            }

            JOptionPane.showMessageDialog(this,
                "✅ Data stok berhasil diekspor!\nFile: " + file.getAbsolutePath(),
                "Ekspor Berhasil", JOptionPane.INFORMATION_MESSAGE);

            try { Desktop.getDesktop().open(file.getParentFile()); }
            catch (Exception ignored) {}

        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal mengekspor ke CSV: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_jButton1ActionPerformed

    /**
     * Tombol "Hapus Barang" (jButton5) — hapus data barang berdasarkan
     * ID yang tertera di jTextField6, setelah konfirmasi pengguna.
     */
    private void jButton5ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton5ActionPerformed
        String inputId = jTextField6.getText().trim();

        if (inputId.isEmpty() || inputId.equals("Masukkan ID Barang")) {
            JOptionPane.showMessageDialog(this,
                "Masukkan ID Barang yang ingin dihapus terlebih dahulu!\n"
                + "Tip: Klik baris pada tabel untuk mengisi form secara otomatis.",
                "Input Kosong", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!inputId.matches("\\d+")) {
            JOptionPane.showMessageDialog(this,
                "ID Barang harus berupa angka! (contoh: 5)",
                "Format Salah", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int idBarang = Integer.parseInt(inputId);
        String namaTampil = jTextField7.getText().trim();

        int konfirm = JOptionPane.showConfirmDialog(this,
            "⚠️ Anda yakin ingin menghapus barang berikut?\n"
            + "─────────────────────────────\n"
            + "ID   : " + idBarang + "\n"
            + "Nama : " + (namaTampil.isEmpty() ? "(tidak diketahui)" : namaTampil) + "\n"
            + "─────────────────────────────\n"
            + "Tindakan ini tidak dapat dibatalkan!",
            "Konfirmasi Hapus Barang",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE);

        if (konfirm != JOptionPane.YES_OPTION) return;

        try (Connection conn = koneksiDatabase()) {
            // Pastikan ID benar-benar ada sebelum menghapus
            try (PreparedStatement psCek = conn.prepareStatement(
                    "SELECT id FROM barang WHERE id = ?")) {
                psCek.setInt(1, idBarang);
                try (ResultSet rsCek = psCek.executeQuery()) {
                    if (!rsCek.next()) {
                        JOptionPane.showMessageDialog(this,
                            "ID [" + idBarang + "] tidak ditemukan di database.\n"
                            + "Data mungkin sudah dihapus sebelumnya.",
                            "Data Tidak Ditemukan", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM barang WHERE id = ?")) {
                ps.setInt(1, idBarang);
                int affected = ps.executeUpdate();

                if (affected > 0) {
                    JOptionPane.showMessageDialog(this,
                        "✅ Barang dengan ID [" + idBarang + "] berhasil dihapus!",
                        "Hapus Berhasil", JOptionPane.INFORMATION_MESSAGE);
                    muatTabelStok();
                    muatKomboBarang();
                    resetFormStok();
                } else {
                    JOptionPane.showMessageDialog(this,
                        "Gagal menghapus data. Silakan coba lagi.",
                        "Hapus Gagal", JOptionPane.ERROR_MESSAGE);
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Gagal menghapus barang: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_jButton5ActionPerformed

    /**
     * Tombol "Reset Form" (jButton6) — kembalikan Form Data Barang
     * ke kondisi placeholder awal.
     */
    private void jButton6ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton6ActionPerformed
        resetFormStok();
    }//GEN-LAST:event_jButton6ActionPerformed

    /**
     * Tombol "Simpan Barang" (jButton4) — Upsert logic:
     * INSERT jika ID belum ada di DB, UPDATE jika sudah ada.
     */
    private void jButton4ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton4ActionPerformed
        String inputId    = jTextField6.getText().trim();
        String inputNama  = jTextField7.getText().trim();
        String inputHarga = jTextField8.getText().trim();
        String inputStok  = jTextField9.getText().trim();

        // Validasi: tidak boleh kosong atau masih placeholder
        if (inputId.isEmpty()    || inputId.equals("Masukkan ID Barang")
         || inputNama.isEmpty()  || inputNama.equals("Masukkan nama produk disini...")
         || inputHarga.isEmpty() || inputHarga.equals("Masukkan harga satuan produk disini...")
         || inputStok.isEmpty()  || inputStok.equals("Masukkan Jumlah stok disini...")) {
            JOptionPane.showMessageDialog(this,
                "Semua field (ID, Nama Produk, Harga Satuan, Stok) wajib diisi!",
                "Input Tidak Lengkap", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!inputId.matches("\\d+")) {
            JOptionPane.showMessageDialog(this,
                "ID Barang harus berupa angka bulat positif! (contoh: 16)",
                "Format ID Salah", JOptionPane.WARNING_MESSAGE);
            jTextField6.requestFocus();
            return;
        }

        int idBarang, hargaSatuan, stokBarang;
        try {
            idBarang = Integer.parseInt(inputId);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                "ID Barang tidak valid! Masukkan angka di antara 1 - " + Integer.MAX_VALUE,
                "Format ID Salah", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            hargaSatuan = Integer.parseInt(inputHarga);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                "Harga Satuan harus berupa angka bulat! (contoh: 15000)",
                "Format Harga Salah", JOptionPane.WARNING_MESSAGE);
            jTextField8.requestFocus();
            return;
        }
        try {
            stokBarang = Integer.parseInt(inputStok);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                "Stok harus berupa angka bulat! (contoh: 50)",
                "Format Stok Salah", JOptionPane.WARNING_MESSAGE);
            jTextField9.requestFocus();
            return;
        }

        if (hargaSatuan < 0) {
            JOptionPane.showMessageDialog(this,
                "Harga Satuan tidak boleh negatif!",
                "Nilai Tidak Valid", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (stokBarang < 0) {
            JOptionPane.showMessageDialog(this,
                "Stok tidak boleh negatif!",
                "Nilai Tidak Valid", JOptionPane.WARNING_MESSAGE);
            return;
        }

        // ─── Upsert: cek keberadaan ID, lalu INSERT atau UPDATE ──────────────
        try (Connection conn = koneksiDatabase()) {

            boolean idSudahAda;
            try (PreparedStatement psCek = conn.prepareStatement(
                    "SELECT id FROM barang WHERE id = ?")) {
                psCek.setInt(1, idBarang);
                try (ResultSet rsCek = psCek.executeQuery()) {
                    idSudahAda = rsCek.next();
                }
            }

            if (idSudahAda) {
                // ── UPDATE ────────────────────────────────────────────────────
                try (PreparedStatement psUpd = conn.prepareStatement(
                        "UPDATE barang SET nama_produk = ?, harga_satuan = ?, stok = ? "
                        + "WHERE id = ?")) {
                    psUpd.setString(1, inputNama);
                    psUpd.setInt(2,    hargaSatuan);
                    psUpd.setInt(3,    stokBarang);
                    psUpd.setInt(4,    idBarang);
                    int affected = psUpd.executeUpdate();

                    if (affected > 0) {
                        JOptionPane.showMessageDialog(this,
                            "✅ Data barang berhasil diubah!\n"
                            + "─────────────────────────────\n"
                            + "ID           : " + idBarang + "\n"
                            + "Nama Produk  : " + inputNama + "\n"
                            + "Harga Satuan : Rp " + RUPIAH_FMT.format(hargaSatuan) + "\n"
                            + "Stok         : " + stokBarang + " unit",
                            "Update Berhasil", JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(this,
                            "Gagal mengupdate data. Silakan coba lagi.",
                            "Update Gagal", JOptionPane.ERROR_MESSAGE);
                    }
                }
            } else {
                // ── INSERT ────────────────────────────────────────────────────
                try (PreparedStatement psIns = conn.prepareStatement(
                        "INSERT INTO barang (id, nama_produk, harga_satuan, stok) "
                        + "VALUES (?, ?, ?, ?)")) {
                    psIns.setInt(1,    idBarang);
                    psIns.setString(2, inputNama);
                    psIns.setInt(3,    hargaSatuan);
                    psIns.setInt(4,    stokBarang);
                    int affected = psIns.executeUpdate();

                    if (affected > 0) {
                        JOptionPane.showMessageDialog(this,
                            "✅ Data barang baru berhasil ditambahkan!\n"
                            + "─────────────────────────────\n"
                            + "ID           : " + idBarang + "\n"
                            + "Nama Produk  : " + inputNama + "\n"
                            + "Harga Satuan : Rp " + RUPIAH_FMT.format(hargaSatuan) + "\n"
                            + "Stok         : " + stokBarang + " unit",
                            "Tambah Berhasil", JOptionPane.INFORMATION_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(this,
                            "Gagal menambahkan data. Silakan coba lagi.",
                            "Tambah Gagal", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }

            muatTabelStok();
            muatKomboBarang();
            resetFormStok();

        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                "Operasi database gagal: " + e.getMessage(),
                "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_jButton4ActionPerformed

    // =========================================================================
    //  ─── TAB STOK BARANG: HELPER ──────────────────────────────────────────────
    // =========================================================================

    /** Reset semua field Form Data Barang ke placeholder awal. */
    private void resetFormStok() {
        jTextField6.setText("Masukkan ID Barang");
        jTextField6.setForeground(new java.awt.Color(153, 153, 153));
        jTextField7.setText("Masukkan nama produk disini...");
        jTextField7.setForeground(new java.awt.Color(153, 153, 153));
        jTextField8.setText("Masukkan harga satuan produk disini...");
        jTextField8.setForeground(new java.awt.Color(153, 153, 153));
        jTextField9.setText("Masukkan Jumlah stok disini...");
        jTextField9.setForeground(new java.awt.Color(153, 153, 153));
        tabelKeranjang1.clearSelection();
    }

    // =========================================================================
    //  ─── EVENT HANDLER KOSONG (DIKELOLA NETBEANS GUI BUILDER) ────────────────
    //  ATURAN KERAS: Jangan hapus atau ubah method di bawah ini.
    //  Method ini terikat ke komponen via .form file; menghapusnya
    //  akan merusak desain GUI dan menyebabkan error kompilasi.
    // =========================================================================

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void btnTambahMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_btnTambahMouseClicked
        // Logika utama ada di btnTambahActionPerformed – Dikelola oleh NetBeans
    }//GEN-LAST:event_btnTambahMouseClicked

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void txtJumlahActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_txtJumlahActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_txtJumlahActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField1ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField1ActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField2ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField2ActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField3ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField3ActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField5ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField5ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField5ActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField6ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField6ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField6ActionPerformed

    /** Dikelola oleh NetBeans GUI Builder — biarkan kosong. */
    private void jTextField9ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jTextField9ActionPerformed
        // Dikelola oleh NetBeans
    }//GEN-LAST:event_jTextField9ActionPerformed

    // =========================================================================
    //  initComponents  –  JANGAN DIUBAH (dikelola sepenuhnya oleh NetBeans GUI Builder)
    // =========================================================================
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jScrollPane1 = new javax.swing.JScrollPane();
        jTable1 = new javax.swing.JTable();
        jTabbedPane1 = new javax.swing.JTabbedPane();
        jPanel1 = new javax.swing.JPanel();
        jPanel3 = new javax.swing.JPanel();
        jScrollPane2 = new javax.swing.JScrollPane();
        tabelKeranjang = new javax.swing.JTable();
        jLabel7 = new javax.swing.JLabel();
        btnHapusItem = new javax.swing.JButton();
        btnEdit = new javax.swing.JButton();
        jTextField1 = new javax.swing.JTextField();
        jLabel3 = new javax.swing.JLabel();
        txtJumlah = new javax.swing.JTextField();
        jLabel4 = new javax.swing.JLabel();
        cboNamaProduk = new javax.swing.JComboBox<>();
        jLabel2 = new javax.swing.JLabel();
        jLabel6 = new javax.swing.JLabel();
        jTextField3 = new javax.swing.JTextField();
        btnTambah = new javax.swing.JButton();
        jLabel13 = new javax.swing.JLabel();
        jPanel4 = new javax.swing.JPanel();
        jButton3 = new javax.swing.JButton();
        jTextField5 = new javax.swing.JTextField();
        jLabel8 = new javax.swing.JLabel();
        jLabel5 = new javax.swing.JLabel();
        jTextField2 = new javax.swing.JTextField();
        jScrollPane3 = new javax.swing.JScrollPane();
        jTextArea1 = new javax.swing.JTextArea();
        jLabel9 = new javax.swing.JLabel();
        jPanel2 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        jTextField4 = new javax.swing.JTextField();
        jScrollPane4 = new javax.swing.JScrollPane();
        tabelKeranjang1 = new javax.swing.JTable();
        jPanel5 = new javax.swing.JPanel();
        jLabel14 = new javax.swing.JLabel();
        jLabel15 = new javax.swing.JLabel();
        jLabel16 = new javax.swing.JLabel();
        jLabel17 = new javax.swing.JLabel();
        jLabel18 = new javax.swing.JLabel();
        jTextField6 = new javax.swing.JTextField();
        jTextField7 = new javax.swing.JTextField();
        jTextField8 = new javax.swing.JTextField();
        jTextField9 = new javax.swing.JTextField();
        jButton4 = new javax.swing.JButton();
        jButton5 = new javax.swing.JButton();
        jButton6 = new javax.swing.JButton();
        jButton2 = new javax.swing.JButton();
        jButton1 = new javax.swing.JButton();
        jLabel10 = new javax.swing.JLabel();
        jLabel11 = new javax.swing.JLabel();

        jTable1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null}
            },
            new String [] {
                "Title 1", "Title 2", "Title 3", "Title 4"
            }
        ));
        jScrollPane1.setViewportView(jTable1);

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);

        tabelKeranjang.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null},
                {null, null, null, null, null},
                {null, null, null, null, null},
                {null, null, null, null, null}
            },
            new String [] {
                "ID", "Nama Produk", "Harga Satuan", "Jumlah", "Total"
            }
        ));
        tabelKeranjang.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tabelKeranjangMouseClicked(evt);
            }
        });
        jScrollPane2.setViewportView(tabelKeranjang);

        jLabel7.setFont(new java.awt.Font("Microsoft YaHei", 1, 14)); // NOI18N
        jLabel7.setText("List Barang");

        btnHapusItem.setBackground(new java.awt.Color(204, 51, 0));
        btnHapusItem.setForeground(new java.awt.Color(255, 255, 255));
        btnHapusItem.setText("Hapus Item");
        btnHapusItem.addActionListener(this::btnHapusItemActionPerformed);

        btnEdit.setText("Edit Jumlah");
        btnEdit.addActionListener(this::btnEditActionPerformed);

        jTextField1.setForeground(new java.awt.Color(153, 153, 153));
        jTextField1.setText("Masukkan harga satuan barang disini...");
        jTextField1.addActionListener(this::jTextField1ActionPerformed);

        jLabel3.setText("Harga Satuan");

        txtJumlah.setForeground(new java.awt.Color(153, 153, 153));
        txtJumlah.setText("Masukkan Jumlah barang disini....");
        txtJumlah.addActionListener(this::txtJumlahActionPerformed);

        jLabel4.setText("Jumlah");

        cboNamaProduk.setForeground(new java.awt.Color(153, 153, 153));
        cboNamaProduk.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "(Pilih item disini)", "Pensil", "Buku", "Pulpen" }));
        cboNamaProduk.addActionListener(this::cboNamaProdukActionPerformed);

        jLabel2.setText("Nama Produk");

        jLabel6.setText("Cari Barang");

        jTextField3.setForeground(new java.awt.Color(153, 153, 153));
        jTextField3.setText("Cari barang atau scan barcode...");
        jTextField3.addActionListener(this::jTextField3ActionPerformed);

        btnTambah.setBackground(new java.awt.Color(51, 153, 0));
        btnTambah.setForeground(new java.awt.Color(255, 255, 255));
        btnTambah.setText("Tambah ke Keranjang");
        btnTambah.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                btnTambahMouseClicked(evt);
            }
        });
        btnTambah.addActionListener(this::btnTambahActionPerformed);

        jLabel13.setFont(new java.awt.Font("Microsoft YaHei", 1, 14)); // NOI18N
        jLabel13.setText("Edit Transaksi");

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(67, 67, 67)
                .addComponent(jLabel13))
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(68, 68, 68)
                .addComponent(jLabel6)
                .addGap(57, 57, 57)
                .addComponent(jTextField3, javax.swing.GroupLayout.PREFERRED_SIZE, 711, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(68, 68, 68)
                .addComponent(jLabel2)
                .addGap(45, 45, 45)
                .addComponent(cboNamaProduk, javax.swing.GroupLayout.PREFERRED_SIZE, 711, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(67, 67, 67)
                .addComponent(jLabel7))
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(67, 67, 67)
                .addComponent(jScrollPane2, javax.swing.GroupLayout.PREFERRED_SIZE, 832, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(68, 68, 68)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(btnHapusItem, javax.swing.GroupLayout.PREFERRED_SIZE, 141, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(12, 12, 12)
                        .addComponent(btnEdit, javax.swing.GroupLayout.PREFERRED_SIZE, 142, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(231, 231, 231)
                        .addComponent(btnTambah, javax.swing.GroupLayout.PREFERRED_SIZE, 185, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(jLabel4, javax.swing.GroupLayout.PREFERRED_SIZE, 94, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(35, 35, 35)
                        .addComponent(txtJumlah, javax.swing.GroupLayout.PREFERRED_SIZE, 295, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(18, 18, 18)
                        .addComponent(jLabel3)
                        .addGap(18, 18, 18)
                        .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, 298, javax.swing.GroupLayout.PREFERRED_SIZE))))
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(23, 23, 23)
                .addComponent(jLabel13)
                .addGap(24, 24, 24)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(3, 3, 3)
                        .addComponent(jLabel6))
                    .addComponent(jTextField3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(12, 12, 12)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(3, 3, 3)
                        .addComponent(jLabel2))
                    .addComponent(cboNamaProduk, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(12, 12, 12)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel3)
                        .addComponent(txtJumlah, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(3, 3, 3)
                        .addComponent(jLabel4)))
                .addGap(12, 12, 12)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(btnHapusItem)
                    .addComponent(btnEdit)
                    .addComponent(btnTambah))
                .addGap(24, 24, 24)
                .addComponent(jLabel7)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane2, javax.swing.GroupLayout.PREFERRED_SIZE, 410, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
        );

        jButton3.setBackground(new java.awt.Color(0, 153, 0));
        jButton3.setForeground(new java.awt.Color(255, 255, 255));
        jButton3.setText("Bayar");
        jButton3.addActionListener(this::jButton3ActionPerformed);

        jTextField5.setFont(new java.awt.Font("Microsoft YaHei", 1, 14)); // NOI18N
        jTextField5.addActionListener(this::jTextField5ActionPerformed);

        jLabel8.setText("Total Bayar");

        jLabel5.setText("Total Item");

        jTextField2.addActionListener(this::jTextField2ActionPerformed);

        jTextArea1.setColumns(20);
        jTextArea1.setRows(5);
        jScrollPane3.setViewportView(jTextArea1);

        jLabel9.setFont(new java.awt.Font("Microsoft YaHei", 1, 14)); // NOI18N
        jLabel9.setText("Keranjang Belanja");

        javax.swing.GroupLayout jPanel4Layout = new javax.swing.GroupLayout(jPanel4);
        jPanel4.setLayout(jPanel4Layout);
        jPanel4Layout.setHorizontalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel9, javax.swing.GroupLayout.PREFERRED_SIZE, 154, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                        .addComponent(jButton3, javax.swing.GroupLayout.PREFERRED_SIZE, 180, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                            .addComponent(jScrollPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 264, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGroup(javax.swing.GroupLayout.Alignment.LEADING, jPanel4Layout.createSequentialGroup()
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jLabel8)
                                    .addComponent(jLabel5))
                                .addGap(25, 25, 25)
                                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                                    .addComponent(jTextField5)
                                    .addComponent(jTextField2))))))
                .addGap(12, 12, 12))
        );
        jPanel4Layout.setVerticalGroup(
            jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel4Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel9, javax.swing.GroupLayout.PREFERRED_SIZE, 18, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 482, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel5)
                    .addComponent(jTextField2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel4Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel8)
                    .addComponent(jTextField5, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jButton3, javax.swing.GroupLayout.PREFERRED_SIZE, 32, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(9, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
        jPanel1.setLayout(jPanel1Layout);
        jPanel1Layout.setHorizontalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jPanel3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(jPanel4, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
        );
        jPanel1Layout.setVerticalGroup(
            jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel1Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(jPanel4, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jPanel3, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap(24, Short.MAX_VALUE))
        );

        jTabbedPane1.addTab("Transaksi", jPanel1);

        jLabel1.setText("Cari Barang");

        jTextField4.setForeground(new java.awt.Color(153, 153, 153));
        jTextField4.setText("Cari ID, Nama Barang...");

        tabelKeranjang1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null}
            },
            new String [] {
                "ID", "Nama Produk", "Harga Satuan", "Jumlah Stok"
            }
        ));
        tabelKeranjang1.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tabelKeranjang1MouseClicked(evt);
            }
        });
        jScrollPane4.setViewportView(tabelKeranjang1);

        jLabel14.setFont(new java.awt.Font("Microsoft YaHei", 1, 14)); // NOI18N
        jLabel14.setText("Form Data Barang");

        jLabel15.setText("ID Barang");

        jLabel16.setText("Nama Produk");

        jLabel17.setText("Harga Satuan");

        jLabel18.setText("Stok");

        jTextField6.setForeground(new java.awt.Color(153, 153, 153));
        jTextField6.setText("Masukkan ID Barang");
        jTextField6.setCaretColor(new java.awt.Color(153, 153, 153));
        jTextField6.addActionListener(this::jTextField6ActionPerformed);

        jTextField7.setForeground(new java.awt.Color(153, 153, 153));
        jTextField7.setText("Masukkan nama produk disini...");
        jTextField7.setToolTipText("Masukkan nama produk disini...");

        jTextField8.setForeground(new java.awt.Color(153, 153, 153));
        jTextField8.setText("Masukkan harga satuan produk disini...");

        jTextField9.setForeground(new java.awt.Color(153, 153, 153));
        jTextField9.setText("Masukkan Jumlah stok disini...");
        jTextField9.addActionListener(this::jTextField9ActionPerformed);

        jButton4.setBackground(new java.awt.Color(0, 153, 51));
        jButton4.setForeground(new java.awt.Color(255, 255, 255));
        jButton4.setText("Simpan Barang");
        jButton4.setOpaque(true);
        jButton4.addActionListener(this::jButton4ActionPerformed);

        jButton5.setBackground(new java.awt.Color(255, 0, 0));
        jButton5.setForeground(new java.awt.Color(255, 255, 255));
        jButton5.setText("Hapus Barang");
        jButton5.addActionListener(this::jButton5ActionPerformed);

        jButton6.setText("Reset Form");
        jButton6.addActionListener(this::jButton6ActionPerformed);

        jButton2.setText("Cek ID");
        jButton2.addActionListener(this::jButton2ActionPerformed);

        jButton1.setBackground(new java.awt.Color(153, 153, 0));
        jButton1.setForeground(new java.awt.Color(204, 255, 255));
        jButton1.setText("Cetak Excel");
        jButton1.addActionListener(this::jButton1ActionPerformed);

        javax.swing.GroupLayout jPanel5Layout = new javax.swing.GroupLayout(jPanel5);
        jPanel5.setLayout(jPanel5Layout);
        jPanel5Layout.setHorizontalGroup(
            jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel5Layout.createSequentialGroup()
                .addGap(0, 0, 0)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel14)
                    .addGroup(jPanel5Layout.createSequentialGroup()
                        .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jLabel15)
                            .addComponent(jLabel16)
                            .addComponent(jLabel17)
                            .addComponent(jLabel18))
                        .addGap(32, 32, 32)
                        .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(jPanel5Layout.createSequentialGroup()
                                .addComponent(jButton6, javax.swing.GroupLayout.PREFERRED_SIZE, 182, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(51, 51, 51)
                                .addComponent(jButton5, javax.swing.GroupLayout.PREFERRED_SIZE, 182, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(jButton4, javax.swing.GroupLayout.PREFERRED_SIZE, 204, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(jButton2, javax.swing.GroupLayout.PREFERRED_SIZE, 167, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(18, 18, 18)
                                .addComponent(jButton1, javax.swing.GroupLayout.PREFERRED_SIZE, 222, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addGap(0, 34, Short.MAX_VALUE))
                            .addComponent(jTextField7)
                            .addComponent(jTextField8)
                            .addComponent(jTextField9)
                            .addComponent(jTextField6))))
                .addGap(0, 0, 0))
        );
        jPanel5Layout.setVerticalGroup(
            jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel5Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel14)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel15, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jTextField6, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel16, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jTextField7, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel17, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jTextField8, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel18, javax.swing.GroupLayout.DEFAULT_SIZE, 25, Short.MAX_VALUE)
                    .addComponent(jTextField9, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel5Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton4)
                    .addComponent(jButton5)
                    .addComponent(jButton6)
                    .addComponent(jButton2)
                    .addComponent(jButton1))
                .addContainerGap())
        );

        javax.swing.GroupLayout jPanel2Layout = new javax.swing.GroupLayout(jPanel2);
        jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGap(26, 26, 26)
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jPanel5, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(jPanel2Layout.createSequentialGroup()
                        .addComponent(jLabel1)
                        .addGap(18, 18, 18)
                        .addComponent(jTextField4)
                        .addGap(468, 468, 468))
                    .addComponent(jScrollPane4))
                .addContainerGap())
        );
        jPanel2Layout.setVerticalGroup(
            jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel2Layout.createSequentialGroup()
                .addGap(27, 27, 27)
                .addGroup(jPanel2Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jTextField4, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel1))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel5, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 27, Short.MAX_VALUE)
                .addComponent(jScrollPane4, javax.swing.GroupLayout.PREFERRED_SIZE, 392, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
        );

        jTabbedPane1.addTab("Stok Barang", jPanel2);

        jLabel10.setFont(new java.awt.Font("Impact", 0, 24)); // NOI18N
        jLabel10.setText("MiniMarket POS");

        jLabel11.setFont(new java.awt.Font("Microsoft YaHei", 1, 18)); // NOI18N
        jLabel11.setText("Operator Kasir");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addGap(17, 17, 17)
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jLabel11)
                            .addComponent(jLabel10)))
                    .addGroup(layout.createSequentialGroup()
                        .addContainerGap()
                        .addComponent(jTabbedPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 1246, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(72, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                .addGap(12, 12, 12)
                .addComponent(jLabel10)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel11)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jTabbedPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 730, javax.swing.GroupLayout.PREFERRED_SIZE))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    // =========================================================================
    //  ─── EVENT HANDLER: jButton1 ("Cek ID" di Form Data Barang) ─────────────
    //  Catatan: di initComponents, jButton1 berteks "Cek ID" dan terhubung
    //  ke jButton1ActionPerformed. Handler ini mendelegasikan ke logika
    //  jButton2ActionPerformed (Cari/Cek ID) agar konsisten dengan desain UI.
    // =========================================================================

    

    // =========================================================================
    //  ─── MAIN ────────────────────────────────────────────────────────────────
    // =========================================================================

    public static void main(String[] args) {
        // Coba terapkan Look and Feel Nimbus untuk tampilan modern
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info :
                    javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ex) {
            LOGGER.log(java.util.logging.Level.SEVERE, "Gagal set LookAndFeel Nimbus", ex);
        }

        SwingUtilities.invokeLater(() -> new sistem_kasir().setVisible(true));
    }

    // =========================================================================
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnEdit;
    private javax.swing.JButton btnHapusItem;
    private javax.swing.JButton btnTambah;
    private javax.swing.JComboBox<String> cboNamaProduk;
    private javax.swing.JButton jButton1;
    private javax.swing.JButton jButton2;
    private javax.swing.JButton jButton3;
    private javax.swing.JButton jButton4;
    private javax.swing.JButton jButton5;
    private javax.swing.JButton jButton6;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel11;
    private javax.swing.JLabel jLabel13;
    private javax.swing.JLabel jLabel14;
    private javax.swing.JLabel jLabel15;
    private javax.swing.JLabel jLabel16;
    private javax.swing.JLabel jLabel17;
    private javax.swing.JLabel jLabel18;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel5;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel8;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JPanel jPanel4;
    private javax.swing.JPanel jPanel5;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JScrollPane jScrollPane3;
    private javax.swing.JScrollPane jScrollPane4;
    private javax.swing.JTabbedPane jTabbedPane1;
    private javax.swing.JTable jTable1;
    private javax.swing.JTextArea jTextArea1;
    private javax.swing.JTextField jTextField1;
    private javax.swing.JTextField jTextField2;
    private javax.swing.JTextField jTextField3;
    private javax.swing.JTextField jTextField4;
    private javax.swing.JTextField jTextField5;
    private javax.swing.JTextField jTextField6;
    private javax.swing.JTextField jTextField7;
    private javax.swing.JTextField jTextField8;
    private javax.swing.JTextField jTextField9;
    private javax.swing.JTable tabelKeranjang;
    private javax.swing.JTable tabelKeranjang1;
    private javax.swing.JTextField txtJumlah;
    // End of variables declaration//GEN-END:variables
}
