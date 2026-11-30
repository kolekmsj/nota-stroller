package id.kasir.stroller;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.text.NumberFormat;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private EditText etCustomerName;
    private EditText etStrollerType;
    private EditText etDays;
    private EditText etDailyRate;
    private TextView tvPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etCustomerName = findViewById(R.id.etCustomerName);
        etStrollerType = findViewById(R.id.etStrollerType);
        etDays = findViewById(R.id.etDays);
        etDailyRate = findViewById(R.id.etDailyRate);
        tvPreview = findViewById(R.id.tvPreview);

        Button btnGenerate = findViewById(R.id.btnGenerateReceipt);
        Button btnPrint = findViewById(R.id.btnPrintBluetooth);

        btnGenerate.setOnClickListener(v -> generateReceipt());
        btnPrint.setOnClickListener(v ->
                Toast.makeText(this, "Siapkan koneksi printer Bluetooth / ekspor nota", Toast.LENGTH_SHORT).show()
        );
    }

    private void generateReceipt() {
        String customer = etCustomerName.getText().toString().trim();
        String stroller = etStrollerType.getText().toString().trim();
        String daysStr = etDays.getText().toString().trim();
        String rateStr = etDailyRate.getText().toString().trim();

        if (customer.isEmpty()) customer = "Pelanggan Umum";
        if (stroller.isEmpty()) stroller = "Stroller Cabin";

        int days = 1;
        long rate = 35000L;
        try {
            if (!daysStr.isEmpty()) days = Math.max(1, Integer.parseInt(daysStr));
            if (!rateStr.isEmpty()) rate = Math.max(0L, Long.parseLong(rateStr));
        } catch (NumberFormatException ignored) {
        }

        long total = days * rate;
        NumberFormat rupiah = NumberFormat.getCurrencyInstance(new Locale("id", "ID"));

        String receipt = "=== STROLLER NOTA ===\n"
                + "Penyewa : " + customer + "\n"
                + "Unit    : " + stroller + "\n"
                + "Durasi  : " + days + " hari\n"
                + "Tarif   : " + rupiah.format(rate) + "/hari\n"
                + "------------------------\n"
                + "TOTAL   : " + rupiah.format(total) + "\n"
                + "Terima kasih telah menyewa!";

        tvPreview.setText(receipt);
    }
}
