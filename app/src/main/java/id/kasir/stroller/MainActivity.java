package id.kasir.stroller;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {
    private WebView webView;
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN
                }, 101);
            }
        }

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);

        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/index.html");

        setContentView(webView);
    }

    public class AndroidBridge {

        @JavascriptInterface
        public void printToPdf(final String jobName) {
            runOnUiThread(() -> {
                PrintManager printManager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (printManager != null) {
                    PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter(jobName);
                    PrintAttributes attributes = new PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
                            .setResolution(new PrintAttributes.Resolution("pdf", "pdf", 300, 300))
                            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                            .build();
                    printManager.print(jobName, adapter, attributes);
                }
            });
        }

        @JavascriptInterface
        public String getPairedPrinters() {
            JSONArray arr = new JSONArray();
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null && adapter.isEnabled()) {
                    Set<BluetoothDevice> devices = adapter.getBondedDevices();
                    for (BluetoothDevice d : devices) {
                        JSONObject obj = new JSONObject();
                        obj.put("name", d.getName());
                        obj.put("address", d.getAddress());
                        arr.put(obj);
                    }
                }
            } catch (SecurityException ignored) {}
            catch (Exception ignored) {}
            return arr.toString();
        }

        @JavascriptInterface
        public void printThermal(final String receiptText, final String targetMac) {
            runOnUiThread(() -> {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) {
                    Toast.makeText(MainActivity.this, "Aktifkan Bluetooth terlebih dahulu!", Toast.LENGTH_SHORT).show();
                    return;
                }

                try {
                    Set<BluetoothDevice> paired = adapter.getBondedDevices();
                    if (paired == null || paired.isEmpty()) {
                        Toast.makeText(MainActivity.this, "Belum ada printer Bluetooth yang dipasangkan.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    if (targetMac != null && !targetMac.isEmpty()) {
                        for (BluetoothDevice d : paired) {
                            if (d.getAddress().equalsIgnoreCase(targetMac)) {
                                kirimKePrinter(d, receiptText);
                                return;
                            }
                        }
                    }

                    final List<BluetoothDevice> list = new ArrayList<>(paired);
                    String[] names = new String[list.size()];
                    for (int i = 0; i < list.size(); i++) {
                        names[i] = list.get(i).getName() + " (" + list.get(i).getAddress() + ")";
                    }

                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Pilih Printer Thermal")
                            .setItems(names, (dialog, which) -> kirimKePrinter(list.get(which), receiptText))
                            .show();

                } catch (SecurityException e) {
                    Toast.makeText(MainActivity.this, "Izin Bluetooth belum diberikan.", Toast.LENGTH_SHORT).show();
                }
            });
        }

        private void kirimKePrinter(final BluetoothDevice device, final String text) {
            new Thread(() -> {
                BluetoothSocket socket = null;
                try {
                    socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                    socket.connect();
                    OutputStream out = socket.getOutputStream();

                    // ESC @ (Init printer) + ESC a 0 (Align Left)
                    out.write(new byte[]{0x1B, 0x40});
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                    out.write(new byte[]{0x0A, 0x0A, 0x0A});
                    out.flush();

                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Struk berhasil dicetak!", Toast.LENGTH_SHORT).show());
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gagal cetak: " + e.getMessage(), Toast.LENGTH_LONG).show());
                } finally {
                    try {
                        if (socket != null) socket.close();
                    } catch (Exception ignored) {}
                }
            }).start();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
