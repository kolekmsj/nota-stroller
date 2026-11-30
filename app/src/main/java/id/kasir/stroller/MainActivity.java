package id.kasir.stroller;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "stroller_nota_prefs";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int REQ_BT_PERMS = 101;

    private DatabaseHelper dbHelper;
    private SharedPreferences prefs;

    private TextView tvHeaderSubtitle;
    private TextView tvStatusBar;
    private TextView tvPreview;
    private String lastReceiptText = "";
    private String lastInvoiceNo = "";
    private String lastCustomerPhone = "";
    private String selectedPrinterMac = "";
    private String selectedPrinterName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new DatabaseHelper(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        selectedPrinterMac = prefs.getString("printer_mac", "");
        selectedPrinterName = prefs.getString("printer_name", "");

        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle);
        tvStatusBar = findViewById(R.id.tvStatusBar);
        tvPreview = findViewById(R.id.tvPreview);

        Button btnPrint = findViewById(R.id.btnPrintBluetooth);
        btnPrint.setOnClickListener(v -> {
            if (lastReceiptText.isEmpty()) {
                Toast.makeText(this, "Buat nota terlebih dahulu lewat menu Nota Sewa Stroller", Toast.LENGTH_SHORT).show();
                openBuatNotaDialog();
                return;
            }
            if (!selectedPrinterMac.isEmpty()) {
                printToBluetoothDevice(selectedPrinterMac, lastReceiptText);
            } else {
                shareReceiptText(lastReceiptText);
            }
        });

        Button btnWhatsApp = findViewById(R.id.btnSendWhatsApp);
        btnWhatsApp.setOnClickListener(v -> sendReceiptToWhatsApp(lastCustomerPhone, lastReceiptText));

        refreshHeaderAndStatus();
        setupAllMenus();
    }

    private void refreshHeaderAndStatus() {
        String shopName = prefs.getString("shop_name", "Stroller Nota");
        String shopTagline = prefs.getString("shop_tagline", "Kasir & Nota Persewaan Stroller");
        tvHeaderSubtitle.setText(shopName + " • " + shopTagline);

        int ready = dbHelper.countReadyUnits();
        int total = dbHelper.countTotalUnits();
        String btLabel = selectedPrinterName.isEmpty() ? "Printer: Belum dipilih" : "Printer: " + selectedPrinterName;
        tvStatusBar.setText(btLabel + " | Unit Ready: " + ready + "/" + total);
    }

    private void setupAllMenus() {
        findViewById(R.id.menuBuatNota).setOnClickListener(v -> openBuatNotaDialog());
        findViewById(R.id.menuPengembalian).setOnClickListener(v -> openPengembalianDialog());
        findViewById(R.id.menuUnitStroller).setOnClickListener(v -> openUnitStrollerDialog());
        findViewById(R.id.menuTarifSewa).setOnClickListener(v -> openTarifSewaDialog());
        findViewById(R.id.menuCetakPdf).setOnClickListener(v -> exportNotaToPdf());
        findViewById(R.id.menuPelanggan).setOnClickListener(v -> openDataPenyewaDialog());
        findViewById(R.id.menuRiwayat).setOnClickListener(v -> openRiwayatDialog());
        findViewById(R.id.menuPrinter).setOnClickListener(v -> openPrinterBluetoothDialog());
        findViewById(R.id.menuProfilToko).setOnClickListener(v -> openProfilTokoDialog());
        findViewById(R.id.menuTentang).setOnClickListener(v -> openTentangDialog());
    }

    private void openBuatNotaDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_buat_nota, null);
        EditText etCustomer = view.findViewById(R.id.etDialogCustomer);
        EditText etPhone = view.findViewById(R.id.etDialogPhone);
        Spinner spUnit = view.findViewById(R.id.spDialogUnit);
        EditText etDays = view.findViewById(R.id.etDialogDays);
        EditText etRate = view.findViewById(R.id.etDialogRate);

        List<String> unitNames = new ArrayList<>();
        List<Integer> unitRates = new ArrayList<>();
        Cursor c = dbHelper.getAllUnits();
        while (c.moveToNext()) {
            String uName = c.getString(c.getColumnIndexOrThrow("unit_name"));
            String uStatus = c.getString(c.getColumnIndexOrThrow("status"));
            int uRate = c.getInt(c.getColumnIndexOrThrow("daily_rate"));
            unitNames.add(uName + " (" + uStatus + ")");
            unitRates.add(uRate);
        }
        c.close();

        if (unitNames.isEmpty()) {
            unitNames.add("Stroller Cabin Ringan (READY)");
            unitRates.add(35000);
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, unitNames);
        spUnit.setAdapter(adapter);
        etDays.setText("1");
        etRate.setText(String.valueOf(unitRates.get(0)));

        spUnit.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (pos >= 0 && pos < unitRates.size()) {
                    etRate.setText(String.valueOf(unitRates.get(pos)));
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        new AlertDialog.Builder(this)
                .setTitle("Buat Nota Sewa Stroller")
                .setView(view)
                .setPositiveButton("Simpan Nota", (dialog, which) -> {
                    String customer = etCustomer.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    int pos = spUnit.getSelectedItemPosition();
                    String rawUnit = unitNames.get(Math.max(0, pos));
                    String cleanUnit = rawUnit.replaceAll("\\s*\\([^)]*\\)$", "").trim();

                    int days = parseIntSafe(etDays.getText().toString().trim(), 1);
                    if (days < 1) days = 1;
                    int rate = parseIntSafe(etRate.getText().toString().trim(), 35000);
                    if (rate < 0) rate = 0;

                    if (customer.isEmpty()) customer = "Pelanggan Umum";
                    if (phone.isEmpty()) phone = "-";

                    int total = days * rate;
                    String invoiceNo = "SN-" + new SimpleDateFormat("yyMMdd-HHmmss", Locale.getDefault()).format(new Date());
                    String nowStr = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());

                    dbHelper.insertTransaction(invoiceNo, customer, phone, cleanUnit, days, rate, total, nowStr);

                    NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));
                    String shopName = prefs.getString("shop_name", "Stroller Nota");
                    String shopAddress = prefs.getString("shop_address", "");

                    StringBuilder sb = new StringBuilder();
                    sb.append("=== ").append(shopName.toUpperCase(Locale.ROOT)).append(" ===\n");
                    if (!shopAddress.isEmpty()) {
                        sb.append(shopAddress).append("\n");
                    }
                    sb.append("No. Nota: ").append(invoiceNo).append("\n");
                    sb.append("Tanggal : ").append(nowStr).append("\n");
                    sb.append("Penyewa : ").append(customer).append("\n");
                    sb.append("No. WA  : ").append(phone).append("\n");
                    sb.append("Unit    : ").append(cleanUnit).append("\n");
                    sb.append("Durasi  : ").append(days).append(" hari\n");
                    sb.append("Tarif   : ").append(rupiah.format(rate)).append("/hari\n");
                    sb.append("----------------------------\n");
                    sb.append("TOTAL   : ").append(rupiah.format(total)).append("\n");
                    sb.append("Status  : SEWA AKTIF\n");
                    sb.append("Terima kasih telah menyewa!");

                    lastInvoiceNo = invoiceNo;
                    lastCustomerPhone = "-".equals(phone) ? "" : phone;
                    lastReceiptText = sb.toString();

                    tvPreview.setText(lastReceiptText);
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Nota " + invoiceNo + " tersimpan", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openPengembalianDialog() {
        Cursor c = dbHelper.getActiveTransactions();
        List<Long> ids = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<String> phones = new ArrayList<>();
        while (c.moveToNext()) {
            long id = c.getLong(c.getColumnIndexOrThrow("id"));
            String inv = c.getString(c.getColumnIndexOrThrow("invoice_no"));
            String cust = c.getString(c.getColumnIndexOrThrow("customer_name"));
            String phone = c.getString(c.getColumnIndexOrThrow("customer_phone"));
            String unit = c.getString(c.getColumnIndexOrThrow("stroller_unit"));
            ids.add(id);
            labels.add(inv + " | " + cust + " (" + unit + ")");
            phones.add("-".equals(phone) ? "" : phone);
        }
        c.close();

        if (ids.isEmpty()) {
            Toast.makeText(this, "Tidak ada transaksi sewa aktif saat ini", Toast.LENGTH_SHORT).show();
            return;
        }

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_pengembalian, null);
        Spinner spActive = view.findViewById(R.id.spActiveTransactions);
        EditText etLateFee = view.findViewById(R.id.etLateFee);
        etLateFee.setText("0");
        spActive.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));

        new AlertDialog.Builder(this)
                .setTitle("Proses Pengembalian Stroller")
                .setView(view)
                .setPositiveButton("Selesaikan Kembali", (dialog, which) -> {
                    int idx = Math.max(0, spActive.getSelectedItemPosition());
                    long txId = ids.get(idx);
                    int lateFee = Math.max(0, parseIntSafe(etLateFee.getText().toString().trim(), 0));
                    if (dbHelper.markReturned(txId, lateFee)) {
                        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));
                        lastCustomerPhone = phones.get(idx);
                        lastReceiptText = "=== NOTA PENGEMBALIAN ===\n"
                                + "Transaksi: " + labels.get(idx) + "\n"
                                + "Denda    : " + rupiah.format(lateFee) + "\n"
                                + "Status   : SELESAI & UNIT READY";
                        tvPreview.setText(lastReceiptText);
                        refreshHeaderAndStatus();
                        Toast.makeText(this, "Unit dikembalikan & status menjadi READY", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openUnitStrollerDialog() {
        List<Long> unitIds = new ArrayList<>();
        List<String> unitItems = new ArrayList<>();
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));

        Cursor c = dbHelper.getAllUnits();
        while (c.moveToNext()) {
            long id = c.getLong(c.getColumnIndexOrThrow("id"));
            String name = c.getString(c.getColumnIndexOrThrow("unit_name"));
            String status = c.getString(c.getColumnIndexOrThrow("status"));
            int rate = c.getInt(c.getColumnIndexOrThrow("daily_rate"));
            unitIds.add(id);
            unitItems.add(name + " [" + status + "] - " + rupiah.format(rate) + "/hari");
        }
        c.close();

        String[] arr = unitItems.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Daftar Unit Stroller (Ketuk untuk ubah status)")
                .setItems(arr, (dialog, which) -> {
                    dbHelper.toggleUnitStatus(unitIds.get(which));
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Status unit diperbarui", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("+ Tambah Unit", (dialog, which) -> openAddUnitDialog())
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void openAddUnitDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_tambah_unit, null);
        EditText etName = view.findViewById(R.id.etNewUnitName);
        EditText etRate = view.findViewById(R.id.etNewUnitRate);
        etRate.setText("35000");

        new AlertDialog.Builder(this)
                .setTitle("Tambah Unit Stroller")
                .setView(view)
                .setPositiveButton("Simpan Unit", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    int rate = Math.max(0, parseIntSafe(etRate.getText().toString().trim(), 35000));
                    if (!name.isEmpty()) {
                        dbHelper.addUnit(name, rate);
                        refreshHeaderAndStatus();
                        Toast.makeText(this, "Unit " + name + " ditambahkan", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openTarifSewaDialog() {
        List<Long> pkgIds = new ArrayList<>();
        List<String> pkgNames = new ArrayList<>();
        List<Integer> pkgDays = new ArrayList<>();
        List<Integer> pkgPrices = new ArrayList<>();
        List<String> displayList = new ArrayList<>();
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));

        Cursor c = dbHelper.getAllPackages();
        while (c.moveToNext()) {
            long id = c.getLong(c.getColumnIndexOrThrow("id"));
            String name = c.getString(c.getColumnIndexOrThrow("package_name"));
            int days = c.getInt(c.getColumnIndexOrThrow("days"));
            int price = c.getInt(c.getColumnIndexOrThrow("price"));
            pkgIds.add(id);
            pkgNames.add(name);
            pkgDays.add(days);
            pkgPrices.add(price);
            displayList.add(name + " (" + days + " hr) -> " + rupiah.format(price));
        }
        c.close();

        new AlertDialog.Builder(this)
                .setTitle("Tarif & Paket Sewa (Ketuk untuk edit harga)")
                .setItems(displayList.toArray(new String[0]), (dialog, which) -> {
                    EditText input = new EditText(this);
                    input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                    input.setText(String.valueOf(pkgPrices.get(which)));

                    new AlertDialog.Builder(this)
                            .setTitle("Ubah Harga " + pkgNames.get(which))
                            .setView(input)
                            .setPositiveButton("Simpan", (d, w) -> {
                                int newPrice = Math.max(0, parseIntSafe(input.getText().toString().trim(), pkgPrices.get(which)));
                                dbHelper.updatePackagePrice(pkgIds.get(which), pkgDays.get(which), newPrice);
                                Toast.makeText(this, "Tarif paket diperbarui", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                })
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void exportNotaToPdf() {
        if (lastReceiptText.isEmpty()) {
            Toast.makeText(this, "Buat nota terlebih dahulu sebelum ekspor PDF", Toast.LENGTH_SHORT).show();
            openBuatNotaDialog();
            return;
        }

        PdfDocument pdfDocument = new PdfDocument();
        PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(300, 480, 1).create();
        PdfDocument.Page page = pdfDocument.startPage(pageInfo);

        Canvas canvas = page.getCanvas();
        Paint paint = new Paint();
        paint.setTextSize(11f);
        paint.setColor(0xFF0F172A);

        int y = 28;
        for (String line : lastReceiptText.split("\n")) {
            canvas.drawText(line, 18, y, paint);
            y += 18;
        }
        pdfDocument.finishPage(page);

        File outDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "StrollerNota");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }
        String fileName = (lastInvoiceNo.isEmpty() ? "Nota-Stroller" : lastInvoiceNo) + ".pdf";
        File outFile = new File(outDir, fileName);

        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            pdfDocument.writeTo(fos);
            Toast.makeText(this, "PDF tersimpan: " + outFile.getAbsolutePath(), Toast.LENGTH_LONG).show();

            Intent sharePdf = new Intent(Intent.ACTION_SEND);
            sharePdf.setType("application/pdf");
            sharePdf.putExtra(Intent.EXTRA_STREAM, Uri.fromFile(outFile));
            sharePdf.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(sharePdf, "Bagikan File PDF Nota"));
        } catch (IOException e) {
            Toast.makeText(this, "Gagal menyimpan PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            pdfDocument.close();
        }
    }

    private void openDataPenyewaDialog() {
        Cursor c = dbHelper.getAllTransactions();
        StringBuilder sb = new StringBuilder();
        int count = 0;
        while (c.moveToNext()) {
            count++;
            String name = c.getString(c.getColumnIndexOrThrow("customer_name"));
            String phone = c.getString(c.getColumnIndexOrThrow("customer_phone"));
            String unit = c.getString(c.getColumnIndexOrThrow("stroller_unit"));
            String status = c.getString(c.getColumnIndexOrThrow("status"));
            sb.append(count).append(". ").append(name)
                    .append(" | WA: ").append(phone)
                    .append("\n   Unit: ").append(unit).append(" [").append(status).append("]\n\n");
        }
        c.close();

        String msg = count == 0 ? "Belum ada data penyewa tersimpan." : sb.toString().trim();
        new AlertDialog.Builder(this)
                .setTitle("Data Penyewa (" + count + ")")
                .setMessage(msg)
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void openRiwayatDialog() {
        Cursor c = dbHelper.getAllTransactions();
        List<String> summaries = new ArrayList<>();
        List<String> fullReceipts = new ArrayList<>();
        List<String> phones = new ArrayList<>();
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));

        while (c.moveToNext()) {
            String inv = c.getString(c.getColumnIndexOrThrow("invoice_no"));
            String cust = c.getString(c.getColumnIndexOrThrow("customer_name"));
            String phone = c.getString(c.getColumnIndexOrThrow("customer_phone"));
            String unit = c.getString(c.getColumnIndexOrThrow("stroller_unit"));
            int days = c.getInt(c.getColumnIndexOrThrow("days"));
            int rate = c.getInt(c.getColumnIndexOrThrow("daily_rate"));
            int total = c.getInt(c.getColumnIndexOrThrow("total_amount"));
            int lateFee = c.getInt(c.getColumnIndexOrThrow("late_fee"));
            String status = c.getString(c.getColumnIndexOrThrow("status"));
            String date = c.getString(c.getColumnIndexOrThrow("created_at"));

            summaries.add(inv + " | " + cust + " | " + rupiah.format(total) + " [" + status + "]");
            phones.add("-".equals(phone) ? "" : phone);

            String receipt = "=== STROLLER NOTA ===\n"
                    + "No. Nota: " + inv + "\n"
                    + "Tanggal : " + date + "\n"
                    + "Penyewa : " + cust + " (" + phone + ")\n"
                    + "Unit    : " + unit + "\n"
                    + "Durasi  : " + days + " hari x " + rupiah.format(rate) + "\n"
                    + "Denda   : " + rupiah.format(lateFee) + "\n"
                    + "TOTAL   : " + rupiah.format(total + lateFee) + "\n"
                    + "Status  : " + status;
            fullReceipts.add(receipt);
        }
        c.close();

        if (summaries.isEmpty()) {
            Toast.makeText(this, "Belum ada riwayat transaksi", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Riwayat Transaksi (Ketuk untuk pratinjau)")
                .setItems(summaries.toArray(new String[0]), (dialog, which) -> {
                    lastReceiptText = fullReceipts.get(which);
                    lastCustomerPhone = phones.get(which);
                    tvPreview.setText(lastReceiptText);
                    Toast.makeText(this, "Nota dimuat ke pratinjau", Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("Tutup", null)
                .show();
    }

    private void openPrinterBluetoothDialog() {
        if (!ensureBluetoothPermissions()) {
            return;
        }

        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            Toast.makeText(this, "Perangkat tidak mendukung Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!adapter.isEnabled()) {
            Toast.makeText(this, "Aktifkan Bluetooth terlebih dahulu", Toast.LENGTH_SHORT).show();
            return;
        }

        Set<BluetoothDevice> bonded = adapter.getBondedDevices();
        List<String> deviceLabels = new ArrayList<>();
        List<String> deviceMacs = new ArrayList<>();
        List<String> deviceNames = new ArrayList<>();

        if (bonded != null) {
            for (BluetoothDevice dev : bonded) {
                String name = dev.getName() != null ? dev.getName() : "Perangkat BT";
                String mac = dev.getAddress();
                deviceLabels.add(name + " (" + mac + ")");
                deviceMacs.add(mac);
                deviceNames.add(name);
            }
        }

        if (deviceLabels.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Printer Bluetooth")
                    .setMessage("Belum ada perangkat Bluetooth yang di-pair di pengaturan HP. Bagikan teks nota ke aplikasi printer thermal sebagai alternatif.")
                    .setPositiveButton("Bagikan Nota", (d, w) -> {
                        if (!lastReceiptText.isEmpty()) shareReceiptText(lastReceiptText);
                    })
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Pilih Printer Bluetooth")
                .setItems(deviceLabels.toArray(new String[0]), (dialog, which) -> {
                    selectedPrinterMac = deviceMacs.get(which);
                    selectedPrinterName = deviceNames.get(which);
                    prefs.edit()
                            .putString("printer_mac", selectedPrinterMac)
                            .putString("printer_name", selectedPrinterName)
                            .apply();
                    refreshHeaderAndStatus();
                    if (!lastReceiptText.isEmpty()) {
                        printToBluetoothDevice(selectedPrinterMac, lastReceiptText);
                    } else {
                        Toast.makeText(this, "Printer dipilih: " + selectedPrinterName, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void printToBluetoothDevice(String macAddress, String textToPrint) {
        if (!ensureBluetoothPermissions()) {
            return;
        }
        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                BluetoothDevice device = adapter.getRemoteDevice(macAddress);
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                adapter.cancelDiscovery();
                socket.connect();

                OutputStream os = socket.getOutputStream();
                String payload = textToPrint + "\n\n\n";
                os.write(payload.getBytes("UTF-8"));
                os.flush();

                runOnUiThread(() -> Toast.makeText(this, "Berhasil mengirim nota ke printer Bluetooth", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Gagal cetak langsung BT, membuka opsi bagikan...", Toast.LENGTH_SHORT).show();
                    shareReceiptText(textToPrint);
                });
            } finally {
                if (socket != null) {
                    try {
                        socket.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }).start();
    }

    private boolean ensureBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                    || ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN},
                        REQ_BT_PERMS);
                return false;
            }
        }
        return true;
    }

    private String normalizeWhatsAppPhone(String rawPhone) {
        if (rawPhone == null) return "";
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return "";
        if (digits.startsWith("0")) {
            return "62" + digits.substring(1);
        }
        return digits;
    }

    private void sendReceiptToWhatsApp(String phoneRaw, String receiptText) {
        if (receiptText == null || receiptText.trim().isEmpty()) {
            Toast.makeText(this, "Buat nota terlebih dahulu sebelum mengirim ke WhatsApp", Toast.LENGTH_SHORT).show();
            openBuatNotaDialog();
            return;
        }

        String normalized = normalizeWhatsAppPhone(phoneRaw);
        if (normalized.isEmpty()) {
            Toast.makeText(this, "Nomor WA penyewa kosong, membuka menu bagikan", Toast.LENGTH_SHORT).show();
            shareReceiptText(receiptText);
            return;
        }

        try {
            String encoded = URLEncoder.encode(receiptText, "UTF-8");
            String url = "https://wa.me/" + normalized + "?text=" + encoded;
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Membuka menu bagikan nota...", Toast.LENGTH_SHORT).show();
            shareReceiptText(receiptText);
        }
    }

    private void shareReceiptText(String text) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Stroller Nota");
        shareIntent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(shareIntent, "Cetak / Bagikan Nota"));
    }

    private void openProfilTokoDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_profil_toko, null);
        EditText etShopName = view.findViewById(R.id.etShopName);
        EditText etShopTagline = view.findViewById(R.id.etShopTagline);
        EditText etShopAddress = view.findViewById(R.id.etShopAddress);

        etShopName.setText(prefs.getString("shop_name", "Stroller Nota"));
        etShopTagline.setText(prefs.getString("shop_tagline", "Kasir & Nota Persewaan Stroller"));
        etShopAddress.setText(prefs.getString("shop_address", ""));

        new AlertDialog.Builder(this)
                .setTitle("Profil Persewaan")
                .setView(view)
                .setPositiveButton("Simpan Profil", (dialog, which) -> {
                    String name = etShopName.getText().toString().trim();
                    String tagline = etShopTagline.getText().toString().trim();
                    String address = etShopAddress.getText().toString().trim();
                    if (name.isEmpty()) name = "Stroller Nota";
                    if (tagline.isEmpty()) tagline = "Kasir & Nota Persewaan Stroller";

                    prefs.edit()
                            .putString("shop_name", name)
                            .putString("shop_tagline", tagline)
                            .putString("shop_address", address)
                            .apply();
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Profil persewaan disimpan", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openTentangDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Tentang Aplikasi")
                .setMessage("Stroller Nota v1.2.0\nAplikasi kasir, nota sewa & pengembalian, manajemen unit & tarif, ekspor PDF, riwayat SQLite, kirim WhatsApp, serta cetak Bluetooth untuk persewaan stroller.")
                .setPositiveButton("Tutup", null)
                .show();
    }

    private int parseIntSafe(String raw, int fallback) {
        try {
            if (raw == null || raw.isEmpty()) return fallback;
            return Integer.parseInt(raw.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
