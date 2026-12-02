package id.kasir.stroller;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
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
    private int paperCharsWidth = 32; // 32 = 58mm, 48 = 80mm
    private boolean autoCutPaper = true;

    private BroadcastReceiver btScanReceiver;
    private boolean isReceiverRegistered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new DatabaseHelper(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        selectedPrinterMac = prefs.getString("printer_mac", "");
        selectedPrinterName = prefs.getString("printer_name", "");
        paperCharsWidth = prefs.getInt("printer_paper_width", 32);
        autoCutPaper = prefs.getBoolean("printer_auto_cut", true);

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
                Toast.makeText(this, "Pilih atau tangkap printer Bluetooth terlebih dahulu", Toast.LENGTH_SHORT).show();
                openPrinterBluetoothDialog();
            }
        });

        Button btnWhatsApp = findViewById(R.id.btnSendWhatsApp);
        btnWhatsApp.setOnClickListener(v -> sendReceiptToWhatsApp(lastCustomerPhone, lastReceiptText));

        refreshHeaderAndStatus();
        setupAllMenus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterScanReceiverSafe();
    }

    private void unregisterScanReceiverSafe() {
        if (isReceiverRegistered && btScanReceiver != null) {
            try {
                unregisterReceiver(btScanReceiver);
            } catch (Exception ignored) {
            }
            isReceiverRegistered = false;
        }
    }

    private void refreshHeaderAndStatus() {
        String shopName = prefs.getString("shop_name", "Stroller Nota");
        String shopTagline = prefs.getString("shop_tagline", "Kasir & Nota Persewaan Stroller");
        tvHeaderSubtitle.setText(shopName + " • " + shopTagline);

        int ready = dbHelper.countReadyUnits();
        int keluar = dbHelper.countRentedUnits();
        int total = dbHelper.countTotalUnits();
        String paperLabel = (paperCharsWidth == 48) ? "80mm" : "58mm";
        String btLabel = selectedPrinterName.isEmpty()
                ? "Printer: Belum dipilih"
                : "Printer: " + selectedPrinterName + " (" + paperLabel + ")";
        tvStatusBar.setText(btLabel + " | Ready: " + ready + "/" + total + " | Keluar: " + keluar);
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
        Spinner spPackage = view.findViewById(R.id.spDialogPackage);
        EditText etDays = view.findViewById(R.id.etDialogDays);
        EditText etRate = view.findViewById(R.id.etDialogRate);
        EditText etDelivery = view.findViewById(R.id.etDialogDelivery);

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

        List<String> pkgLabels = new ArrayList<>();
        List<Integer> pkgDaysList = new ArrayList<>();
        List<Integer> pkgPricesList = new ArrayList<>();
        pkgLabels.add("-- Tarif Harian Manual --");
        pkgDaysList.add(-1);
        pkgPricesList.add(-1);

        Cursor cp = dbHelper.getAllPackages();
        while (cp.moveToNext()) {
            String pName = cp.getString(cp.getColumnIndexOrThrow("package_name"));
            int pDays = cp.getInt(cp.getColumnIndexOrThrow("days"));
            int pPrice = cp.getInt(cp.getColumnIndexOrThrow("price"));
            pkgLabels.add(pName + " (" + pDays + " hr - Rp" + pPrice + ")");
            pkgDaysList.add(pDays);
            pkgPricesList.add(pPrice);
        }
        cp.close();

        spUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, unitNames));
        spPackage.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, pkgLabels));

        etDays.setText("1");
        etRate.setText(String.valueOf(unitRates.get(0)));
        etDelivery.setText("0");

        spUnit.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (spPackage.getSelectedItemPosition() == 0 && pos >= 0 && pos < unitRates.size()) {
                    etRate.setText(String.valueOf(unitRates.get(pos)));
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        spPackage.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (pos > 0 && pos < pkgDaysList.size()) {
                    int pDays = Math.max(1, pkgDaysList.get(pos));
                    int pPrice = Math.max(0, pkgPricesList.get(pos));
                    int perDay = pPrice / pDays;
                    etDays.setText(String.valueOf(pDays));
                    etRate.setText(String.valueOf(perDay));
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
                    int deliveryFee = Math.max(0, parseIntSafe(etDelivery.getText().toString().trim(), 0));

                    if (customer.isEmpty()) customer = "Pelanggan Umum";
                    if (phone.isEmpty()) phone = "-";

                    int pkgPos = spPackage.getSelectedItemPosition();
                    int rentalSubtotal = days * rate;
                    if (pkgPos > 0 && pkgPos < pkgDaysList.size() && days == pkgDaysList.get(pkgPos)) {
                        rentalSubtotal = pkgPricesList.get(pkgPos);
                    }
                    int total = rentalSubtotal + deliveryFee;

                    String invoiceNo = "SN-" + new SimpleDateFormat("yyMMdd-HHmmss", Locale.getDefault()).format(new Date());
                    String nowStr = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());

                    dbHelper.insertTransaction(invoiceNo, customer, phone, cleanUnit, days, rate, deliveryFee, total, nowStr);

                    NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));
                    String shopName = prefs.getString("shop_name", "Stroller Nota");
                    String shopAddress = prefs.getString("shop_address", "");
                    String sep = repeatChar('-', paperCharsWidth);

                    StringBuilder sb = new StringBuilder();
                    sb.append(shopName.toUpperCase(Locale.ROOT)).append("\n");
                    if (!shopAddress.isEmpty()) {
                        sb.append(shopAddress).append("\n");
                    }
                    sb.append(sep).append("\n");
                    sb.append("No. Nota: ").append(invoiceNo).append("\n");
                    sb.append("Tanggal : ").append(nowStr).append("\n");
                    sb.append("Penyewa : ").append(customer).append("\n");
                    sb.append("No. WA  : ").append(phone).append("\n");
                    sb.append("Unit    : ").append(cleanUnit).append("\n");
                    sb.append("Durasi  : ").append(days).append(" hari\n");
                    sb.append("Sewa    : ").append(rupiah.format(rentalSubtotal)).append("\n");
                    sb.append("Ongkir  : ").append(rupiah.format(deliveryFee)).append("\n");
                    sb.append(sep).append("\n");
                    sb.append("TOTAL   : ").append(rupiah.format(total)).append("\n");
                    sb.append("Status  : SEWA AKTIF\n");
                    sb.append(sep).append("\n");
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
                        String sep = repeatChar('-', paperCharsWidth);
                        lastCustomerPhone = phones.get(idx);
                        lastReceiptText = "NOTA PENGEMBALIAN\n"
                                + sep + "\n"
                                + "Transaksi: " + labels.get(idx) + "\n"
                                + "Denda    : " + rupiah.format(lateFee) + "\n"
                                + "Status   : SELESAI & UNIT READY\n"
                                + sep;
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
        List<String> rawNames = new ArrayList<>();
        List<String> unitStatuses = new ArrayList<>();
        List<Integer> unitRates = new ArrayList<>();
        List<String> unitItems = new ArrayList<>();
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));

        Cursor c = dbHelper.getAllUnits();
        while (c.moveToNext()) {
            long id = c.getLong(c.getColumnIndexOrThrow("id"));
            String name = c.getString(c.getColumnIndexOrThrow("unit_name"));
            String status = c.getString(c.getColumnIndexOrThrow("status"));
            int rate = c.getInt(c.getColumnIndexOrThrow("daily_rate"));
            unitIds.add(id);
            rawNames.add(name);
            unitStatuses.add(status);
            unitRates.add(rate);
            unitItems.add(name + " [" + status + "] - " + rupiah.format(rate) + "/hari");
        }
        c.close();

        String[] arr = unitItems.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Daftar Unit (Ketuk: Edit/Hapus)")
                .setItems(arr, (dialog, which) -> openEditUnitDialog(
                        unitIds.get(which), rawNames.get(which), unitRates.get(which), unitStatuses.get(which)))
                .setPositiveButton("+ Tambah Unit", (dialog, which) -> openAddUnitDialog())
                .setNegativeButton("Unit Keluar", (dialog, which) -> openRentedOutUnitsDialog())
                .setNeutralButton("Tutup", null)
                .show();
    }

    private void openRentedOutUnitsDialog() {
        List<Long> rentedIds = new ArrayList<>();
        List<String> rentedLabels = new ArrayList<>();
        Cursor c = dbHelper.getRentedOutUnits();
        while (c.moveToNext()) {
            rentedIds.add(c.getLong(c.getColumnIndexOrThrow("id")));
            rentedLabels.add(c.getString(c.getColumnIndexOrThrow("unit_name")) + " (TERSEWA)");
        }
        c.close();

        if (rentedIds.isEmpty()) {
            Toast.makeText(this, "Tidak ada unit yang sedang keluar / tersewa", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Unit Keluar / Tersewa (Ketuk -> READY)")
                .setItems(rentedLabels.toArray(new String[0]), (dialog, which) -> {
                    dbHelper.setUnitStatus(rentedIds.get(which), "READY");
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Unit ditandai menjadi READY", Toast.LENGTH_SHORT).show();
                })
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
                        dbHelper.addUnit(name, rate, "READY");
                        refreshHeaderAndStatus();
                        Toast.makeText(this, "Unit " + name + " ditambahkan", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openEditUnitDialog(long unitId, String currentName, int currentRate, String currentStatus) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        EditText etName = new EditText(this);
        etName.setHint("Nama unit stroller");
        etName.setText(currentName);
        container.addView(etName);

        EditText etRate = new EditText(this);
        etRate.setHint("Tarif per hari (Rp)");
        etRate.setInputType(InputType.TYPE_CLASS_NUMBER);
        etRate.setText(String.valueOf(currentRate));
        container.addView(etRate);

        Spinner spStatus = new Spinner(this);
        String[] statuses = {"READY", "TERSEWA"};
        spStatus.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, statuses));
        spStatus.setSelection("TERSEWA".equals(currentStatus) ? 1 : 0);
        container.addView(spStatus);

        new AlertDialog.Builder(this)
                .setTitle("Pengaturan Unit Stroller")
                .setView(container)
                .setPositiveButton("Simpan", (dialog, which) -> {
                    String newName = etName.getText().toString().trim();
                    if (newName.isEmpty()) newName = currentName;
                    int newRate = Math.max(0, parseIntSafe(etRate.getText().toString().trim(), currentRate));
                    String newStatus = statuses[Math.max(0, spStatus.getSelectedItemPosition())];
                    dbHelper.updateUnit(unitId, newName, newRate, newStatus);
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Unit diperbarui", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hapus Unit", (dialog, which) -> {
                    dbHelper.deleteUnit(unitId);
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Unit dihapus", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Batal", null)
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
                .setTitle("Tarif & Paket Sewa (Ketuk: Edit/Hapus)")
                .setItems(displayList.toArray(new String[0]), (dialog, which) -> openEditPackageDialog(
                        pkgIds.get(which), pkgNames.get(which), pkgDays.get(which), pkgPrices.get(which)))
                .setPositiveButton("+ Tambah Paket", (dialog, which) -> openAddPackageDialog())
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void openAddPackageDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_tambah_paket, null);
        EditText etName = view.findViewById(R.id.etPackageName);
        EditText etDays = view.findViewById(R.id.etPackageDays);
        EditText etPrice = view.findViewById(R.id.etPackagePrice);
        etDays.setText("3");
        etPrice.setText("100000");

        new AlertDialog.Builder(this)
                .setTitle("Tambah Paket Sewa")
                .setView(view)
                .setPositiveButton("Simpan Paket", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    int days = Math.max(1, parseIntSafe(etDays.getText().toString().trim(), 1));
                    int price = Math.max(0, parseIntSafe(etPrice.getText().toString().trim(), 35000));
                    if (!name.isEmpty()) {
                        dbHelper.addPackage(name, days, price);
                        Toast.makeText(this, "Paket " + name + " ditambahkan", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openEditPackageDialog(long pkgId, String currentName, int currentDays, int currentPrice) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_tambah_paket, null);
        EditText etName = view.findViewById(R.id.etPackageName);
        EditText etDays = view.findViewById(R.id.etPackageDays);
        EditText etPrice = view.findViewById(R.id.etPackagePrice);

        etName.setText(currentName);
        etDays.setText(String.valueOf(currentDays));
        etPrice.setText(String.valueOf(currentPrice));

        new AlertDialog.Builder(this)
                .setTitle("Edit / Hapus Paket Sewa")
                .setView(view)
                .setPositiveButton("Simpan", (dialog, which) -> {
                    String newName = etName.getText().toString().trim();
                    if (newName.isEmpty()) newName = currentName;
                    int newDays = Math.max(1, parseIntSafe(etDays.getText().toString().trim(), currentDays));
                    int newPrice = Math.max(0, parseIntSafe(etPrice.getText().toString().trim(), currentPrice));
                    dbHelper.updatePackage(pkgId, newName, newDays, newPrice);
                    Toast.makeText(this, "Paket diperbarui", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hapus Paket", (dialog, which) -> {
                    dbHelper.deletePackage(pkgId);
                    Toast.makeText(this, "Paket dihapus", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Batal", null)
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
            int delivery = c.getInt(c.getColumnIndexOrThrow("delivery_fee"));
            int total = c.getInt(c.getColumnIndexOrThrow("total_amount"));
            int lateFee = c.getInt(c.getColumnIndexOrThrow("late_fee"));
            String status = c.getString(c.getColumnIndexOrThrow("status"));
            String date = c.getString(c.getColumnIndexOrThrow("created_at"));

            summaries.add(inv + " | " + cust + " | " + rupiah.format(total + lateFee) + " [" + status + "]");
            phones.add("-".equals(phone) ? "" : phone);

            String sep = repeatChar('-', paperCharsWidth);
            String receipt = "STROLLER NOTA\n"
                    + sep + "\n"
                    + "No. Nota: " + inv + "\n"
                    + "Tanggal : " + date + "\n"
                    + "Penyewa : " + cust + " (" + phone + ")\n"
                    + "Unit    : " + unit + "\n"
                    + "Durasi  : " + days + " hari x " + rupiah.format(rate) + "\n"
                    + "Ongkir  : " + rupiah.format(delivery) + "\n"
                    + "Denda   : " + rupiah.format(lateFee) + "\n"
                    + sep + "\n"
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

    // ==================== PENGATURAN & SCAN PRINTER BLUETOOTH ====================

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
            Intent enableBtIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            startActivity(enableBtIntent);
            Toast.makeText(this, "Silakan aktifkan Bluetooth lalu buka kembali menu ini", Toast.LENGTH_SHORT).show();
            return;
        }

        Set<BluetoothDevice> bonded = adapter.getBondedDevices();
        List<String> deviceLabels = new ArrayList<>();
        List<String> deviceMacs = new ArrayList<>();
        List<String> deviceNames = new ArrayList<>();

        if (bonded != null) {
            for (BluetoothDevice dev : bonded) {
                String name = dev.getName() != null ? dev.getName() : "Printer BT";
                String mac = dev.getAddress();
                String activeMark = mac.equals(selectedPrinterMac) ? " [AKTIF]" : "";
                deviceLabels.add(name + " (" + mac + ")" + activeMark);
                deviceMacs.add(mac);
                deviceNames.add(name);
            }
        }

        if (deviceLabels.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Pengaturan Printer Bluetooth")
                    .setMessage("Belum ada printer Bluetooth yang terhubung.\nKetuk 'Tangkap Printer BT' untuk memindai printer thermal di sekitar.")
                    .setPositiveButton("Tangkap Printer BT", (d, w) -> startScanBluetoothPrinters())
                    .setNeutralButton("Setting Kertas", (d, w) -> openPrinterPaperSettingsDialog())
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Pilih Printer Bluetooth (Terpasang)")
                .setItems(deviceLabels.toArray(new String[0]), (dialog, which) -> {
                    selectedPrinterMac = deviceMacs.get(which);
                    selectedPrinterName = deviceNames.get(which);
                    prefs.edit()
                            .putString("printer_mac", selectedPrinterMac)
                            .putString("printer_name", selectedPrinterName)
                            .apply();
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Printer aktif: " + selectedPrinterName, Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("Tangkap Printer BT", (dialog, which) -> startScanBluetoothPrinters())
                .setNeutralButton("Setting & Tes", (dialog, which) -> openPrinterPaperSettingsDialog())
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void startScanBluetoothPrinters() {
        if (!ensureBluetoothPermissions()) {
            return;
        }

        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            Toast.makeText(this, "Pastikan Bluetooth dalam keadaan aktif", Toast.LENGTH_SHORT).show();
            return;
        }

        List<BluetoothDevice> foundDevices = new ArrayList<>();
        List<String> foundLabels = new ArrayList<>();
        ArrayAdapter<String> scanAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, foundLabels);

        AlertDialog scanDialog = new AlertDialog.Builder(this)
                .setTitle("Menangkap Printer Bluetooth...")
                .setAdapter(scanAdapter, (dialog, which) -> {
                    if (adapter.isDiscovering()) {
                        adapter.cancelDiscovery();
                    }
                    unregisterScanReceiverSafe();

                    BluetoothDevice chosen = foundDevices.get(which);
                    String name = chosen.getName() != null ? chosen.getName() : "Printer BT";
                    String mac = chosen.getAddress();

                    if (chosen.getBondState() != BluetoothDevice.BOND_BONDED) {
                        chosen.createBond();
                        Toast.makeText(this, "Memasangkan dengan " + name + "...", Toast.LENGTH_SHORT).show();
                    }

                    selectedPrinterMac = mac;
                    selectedPrinterName = name;
                    prefs.edit()
                            .putString("printer_mac", selectedPrinterMac)
                            .putString("printer_name", selectedPrinterName)
                            .apply();
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Printer tertangkap & dipilih: " + name, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Stop & Tutup", (dialog, which) -> {
                    if (adapter.isDiscovering()) {
                        adapter.cancelDiscovery();
                    }
                    unregisterScanReceiverSafe();
                })
                .create();

        scanDialog.setOnDismissListener(d -> {
            if (adapter.isDiscovering()) {
                adapter.cancelDiscovery();
            }
            unregisterScanReceiverSafe();
        });

        unregisterScanReceiverSafe();
        btScanReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (device != null && device.getAddress() != null) {
                        boolean exists = false;
                        for (BluetoothDevice d : foundDevices) {
                            if (device.getAddress().equals(d.getAddress())) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            foundDevices.add(device);
                            String devName = device.getName() != null ? device.getName() : "Perangkat Tanpa Nama";
                            String bondNote = (device.getBondState() == BluetoothDevice.BOND_BONDED) ? " [Paired]" : " [Baru]";
                            foundLabels.add(devName + "\n" + device.getAddress() + bondNote);
                            scanAdapter.notifyDataSetChanged();
                        }
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                    if (scanDialog.isShowing()) {
                        scanDialog.setTitle(foundDevices.isEmpty()
                                ? "Tidak ada printer BT ditemukan"
                                : "Hasil Scan (" + foundDevices.size() + " perangkat)");
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        registerReceiver(btScanReceiver, filter);
        isReceiverRegistered = true;

        if (adapter.isDiscovering()) {
            adapter.cancelDiscovery();
        }
        adapter.startDiscovery();
        scanDialog.show();
    }

    private void openPrinterPaperSettingsDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        TextView tvInfo = new TextView(this);
        tvInfo.setText("Printer terpilih: " + (selectedPrinterName.isEmpty() ? "Belum ada" : selectedPrinterName + " (" + selectedPrinterMac + ")"));
        container.addView(tvInfo);

        TextView tvPaperLabel = new TextView(this);
        tvPaperLabel.setText("\nLebar Kertas Thermal:");
        container.addView(tvPaperLabel);

        Spinner spPaper = new Spinner(this);
        String[] papers = {"58mm (32 karakter - Standar Kasir Mini)", "80mm (48 karakter - Kertas Lebar)"};
        spPaper.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, papers));
        spPaper.setSelection(paperCharsWidth == 48 ? 1 : 0);
        container.addView(spPaper);

        CheckBox cbAutoCut = new CheckBox(this);
        cbAutoCut.setText("Potong kertas otomatis (Auto-Cut ESC/POS)");
        cbAutoCut.setChecked(autoCutPaper);
        container.addView(cbAutoCut);

        new AlertDialog.Builder(this)
                .setTitle("Setting Printer & Tes Cetak")
                .setView(container)
                .setPositiveButton("Simpan Setting", (dialog, which) -> {
                    paperCharsWidth = (spPaper.getSelectedItemPosition() == 1) ? 48 : 32;
                    autoCutPaper = cbAutoCut.isChecked();
                    prefs.edit()
                            .putInt("printer_paper_width", paperCharsWidth)
                            .putBoolean("printer_auto_cut", autoCutPaper)
                            .apply();
                    refreshHeaderAndStatus();
                    Toast.makeText(this, "Pengaturan printer disimpan", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Tes Print", (dialog, which) -> {
                    paperCharsWidth = (spPaper.getSelectedItemPosition() == 1) ? 48 : 32;
                    autoCutPaper = cbAutoCut.isChecked();
                    prefs.edit()
                            .putInt("printer_paper_width", paperCharsWidth)
                            .putBoolean("printer_auto_cut", autoCutPaper)
                            .apply();
                    refreshHeaderAndStatus();

                    if (selectedPrinterMac.isEmpty()) {
                        Toast.makeText(this, "Pilih / tangkap printer Bluetooth dulu sebelum tes print", Toast.LENGTH_SHORT).show();
                        startScanBluetoothPrinters();
                    } else {
                        String shopName = prefs.getString("shop_name", "STROLLER NOTA");
                        String sep = repeatChar('-', paperCharsWidth);
                        String testText = shopName.toUpperCase(Locale.ROOT) + "\n"
                                + sep + "\n"
                                + "TES PRINT BLUETOOTH BERHASIL\n"
                                + "Printer : " + selectedPrinterName + "\n"
                                + "Kertas  : " + (paperCharsWidth == 48 ? "80mm" : "58mm") + "\n"
                                + sep + "\n"
                                + "Siap mencetak nota sewa!";
                        printToBluetoothDevice(selectedPrinterMac, testText);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private byte[] buildEscPosPayload(String textToPrint) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            // ESC @ (Inisialisasi printer thermal)
            baos.write(new byte[]{0x1B, 0x40});
            // ESC a 0 (Rata kiri)
            baos.write(new byte[]{0x1B, 0x61, 0x00});

            String[] lines = textToPrint.split("\n");
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                if (i == 0) {
                    // Judul toko rata tengah & cetak tebal (ESC a 1, ESC E 1)
                    baos.write(new byte[]{0x1B, 0x61, 0x01, 0x1B, 0x45, 0x01});
                    baos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                    baos.write(new byte[]{0x1B, 0x45, 0x00, 0x1B, 0x61, 0x00});
                } else {
                    baos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }

            // Feed 3 baris kosong agar tulisan tidak terpotong
            baos.write("\n\n\n".getBytes(StandardCharsets.UTF_8));

            if (autoCutPaper) {
                // GS V 66 0 (Partial cut pada printer thermal yang mendukung)
                baos.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
            }
        } catch (IOException ignored) {
        }
        return baos.toByteArray();
    }

    private void printToBluetoothDevice(String macAddress, String textToPrint) {
        if (!ensureBluetoothPermissions()) {
            return;
        }
        Toast.makeText(this, "Menghubungkan ke " + selectedPrinterName + "...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            BluetoothSocket socket = null;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter.isDiscovering()) {
                    adapter.cancelDiscovery();
                }
                BluetoothDevice device = adapter.getRemoteDevice(macAddress);
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();

                OutputStream os = socket.getOutputStream();
                byte[] escPosBytes = buildEscPosPayload(textToPrint);
                os.write(escPosBytes);
                os.flush();

                Thread.sleep(400);
                runOnUiThread(() -> Toast.makeText(this, "Nota berhasil dicetak ke " + selectedPrinterName, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Gagal Terhubung ke Printer")
                        .setMessage("Pastikan printer thermal menyala, kertas terpasang, dan berada dalam jangkauan Bluetooth.\n\nDetail: " + e.getMessage())
                        .setPositiveButton("Pilih / Scan Ulang", (d, w) -> openPrinterBluetoothDialog())
                        .setNeutralButton("Bagikan Teks", (d, w) -> shareReceiptText(textToPrint))
                        .setNegativeButton("Tutup", null)
                        .show());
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
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_BT_PERMS);
            return false;
        }
        return true;
    }

    private String repeatChar(char ch, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(ch);
        }
        return sb.toString();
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
                .setMessage("Stroller Nota v1.4.0\nAplikasi kasir, nota sewa & pengembalian, manajemen unit & unit keluar, paket sewa, ongkos kirim, ekspor PDF, riwayat SQLite, kirim WhatsApp, serta scan & cetak thermal Bluetooth.")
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
