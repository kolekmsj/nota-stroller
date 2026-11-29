import sqlite3
import urllib.parse
from datetime import datetime
from flask import Flask, render_template_string, request, redirect, url_for

app = Flask(__name__)
DB_NAME = "stroller.db"

def init_db():
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute('''CREATE TABLE IF NOT EXISTS settings (
        id INTEGER PRIMARY KEY,
        nama_toko TEXT,
        alamat TEXT,
        no_hp TEXT,
        footer_nota TEXT
    )''')
    c.execute("SELECT COUNT(*) FROM settings")
    if c.fetchone()[0] == 0:
        c.execute("INSERT INTO settings VALUES (1, 'RENTAL STROLLER BERKAH', 'Jl. Contoh No. 123, Surabaya', '08123456789', 'Terima kasih telah menyewa!')")

    c.execute('''CREATE TABLE IF NOT EXISTS strollers (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        nama TEXT NOT NULL,
        harga_per_hari INTEGER NOT NULL
    )''')
    c.execute("SELECT COUNT(*) FROM strollers")
    if c.fetchone()[0] == 0:
        c.execute("INSERT INTO strollers (nama, harga_per_hari) VALUES ('Stroller Cabin Size (Compact)', 25000)")
        c.execute("INSERT INTO strollers (nama, harga_per_hari) VALUES ('Stroller Standard / Reversible', 35000)")
        c.execute("INSERT INTO strollers (nama, harga_per_hari) VALUES ('Stroller Twin (Kembar)', 50000)")

    c.execute('''CREATE TABLE IF NOT EXISTS transaksi (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        no_nota TEXT,
        tanggal TEXT,
        nama_penyewa TEXT,
        wa_penyewa TEXT,
        jaminan TEXT,
        stroller_nama TEXT,
        harga_satuan INTEGER,
        lama_sewa INTEGER,
        deposit INTEGER,
        total INTEGER,
        status TEXT
    )''')
    conn.commit()
    conn.close()

HTML_TEMPLATE = """
<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>POS Sewa Stroller</title>
    <style>
        :root { --primary: #2563eb; --bg: #f1f5f9; --card: #ffffff; --text: #1e293b; }
        body { font-family: system-ui, -apple-system, sans-serif; background: var(--bg); color: var(--text); margin: 0; padding-bottom: 70px; }
        .header { background: var(--primary); color: white; padding: 15px; text-align: center; font-weight: bold; font-size: 1.2rem; position: sticky; top: 0; z-index: 10; }
        .container { padding: 15px; max-width: 600px; margin: auto; }
        .card { background: var(--card); border-radius: 12px; padding: 15px; margin-bottom: 15px; box-shadow: 0 2px 5px rgba(0,0,0,0.05); }
        .form-group { margin-bottom: 12px; }
        label { display: block; font-size: 0.9rem; font-weight: 600; margin-bottom: 4px; }
        input, select, textarea { width: 100%; padding: 10px; border: 1px solid #cbd5e1; border-radius: 8px; box-sizing: border-box; font-size: 1rem; }
        .btn { display: inline-block; width: 100%; padding: 12px; border: none; border-radius: 8px; font-size: 1rem; font-weight: bold; cursor: pointer; text-align: center; text-decoration: none; box-sizing: border-box; margin-top: 5px; }
        .btn-primary { background: var(--primary); color: white; }
        .btn-success { background: #16a34a; color: white; }
        .btn-dark { background: #334155; color: white; }
        .btn-danger { background: #dc2626; color: white; padding: 6px 10px; font-size: 0.85rem; width: auto; }
        .nav { position: fixed; bottom: 0; left: 0; right: 0; background: white; display: flex; border-top: 1px solid #cbd5e1; }
        .nav a { flex: 1; text-align: center; padding: 12px 5px; text-decoration: none; color: #64748b; font-size: 0.85rem; font-weight: bold; }
        .nav a.active { color: var(--primary); border-top: 3px solid var(--primary); }
        .nota-box { font-family: 'Courier New', monospace; background: #fff; border: 1px dashed #000; padding: 15px; font-size: 0.9rem; white-space: pre-wrap; }
        .item-row { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid #e2e8f0; padding: 10px 0; }
    </style>
</head>
<body>
    <div class="header">{{ settings[1] }}</div>
    <div class="container">

    {% if page == 'kasir' %}
        <div class="card">
            <h3>Buat Nota Sewa Baru</h3>
            <form method="POST" action="/buat_nota">
                <div class="form-group">
                    <label>Nama Penyewa</label>
                    <input type="text" name="nama_penyewa" required placeholder="Contoh: Ibu Sarah">
                </div>
                <div class="form-group">
                    <label>No. WhatsApp (Awalan 62 / 08)</label>
                    <input type="tel" name="wa_penyewa" required placeholder="08123456789">
                </div>
                <div class="form-group">
                    <label>Jaminan (KTP / SIM / Deposit)</label>
                    <input type="text" name="jaminan" required placeholder="Contoh: KTP Asli">
                </div>
                <div class="form-group">
                    <label>Pilih Jenis Stroller</label>
                    <select name="stroller_id" required>
                        {% for s in strollers %}
                        <option value="{{ s[0] }}">{{ s[1] }} - Rp {{ "{:,}".format(s[2]) }}/hari</option>
                        {% endfor %}
                    </select>
                </div>
                <div class="form-group">
                    <label>Lama Sewa (Hari)</label>
                    <input type="number" name="lama_sewa" value="1" min="1" required>
                </div>
                <div class="form-group">
                    <label>Uang Deposit / Jaminan Tunai (Rp)</label>
                    <input type="number" name="deposit" value="0" min="0">
                </div>
                <div class="form-group">
                    <label>Status Pembayaran</label>
                    <select name="status">
                        <option value="LUNAS">LUNAS</option>
                        <option value="DP / BELUM LUNAS">DP / BELUM LUNAS</option>
                    </select>
                </div>
                <button type="submit" class="btn btn-primary">Simpan & Cetak Nota</button>
            </form>
        </div>

    {% elif page == 'nota' %}
        <div class="card">
            <div class="nota-box" id="notaText">{{ nota_str }}</div>
            <button onclick="printBluetooth()" class="btn btn-dark">🖨️ Print Thermal (Bluetooth)</button>
            <a href="https://wa.me/{{ wa_clean }}?text={{ wa_encoded }}" target="_blank" class="btn btn-success">📲 Kirim Nota ke WhatsApp</a>
            <a href="/" class="btn btn-primary">⬅️ Transaksi Baru</a>
        </div>

        <script>
        async function printBluetooth() {
            try {
                const text = document.getElementById('notaText').innerText + "\\n\\n\\n";
                const encoder = new TextEncoder();
                const data = encoder.encode(text);

                const device = await navigator.bluetooth.requestDevice({
                    acceptAllDevices: true,
                    optionalServices: ['000018f0-0000-1000-8000-00805f9b34fb']
                });
                const server = await device.gatt.connect();
                const service = await server.getPrimaryService('000018f0-0000-1000-8000-00805f9b34fb');
                const characteristic = await service.getCharacteristic('00002af1-0000-1000-8000-00805f9b34fb');

                const chunkSize = 100;
                for (let i = 0; i < data.length; i += chunkSize) {
                    await characteristic.writeValue(data.slice(i, i + chunkSize));
                }
                alert("Berhasil dicetak!");
            } catch (err) {
                alert("Gagal print Bluetooth: " + err + "\\nPastikan Bluetooth & Lokasi HP aktif, dan gunakan Google Chrome.");
            }
        }
        </script>

    {% elif page == 'riwayat' %}
        <div class="card">
            <h3>Riwayat Transaksi Terakhir</h3>
            {% for t in transaksi %}
            <div class="item-row">
                <div>
                    <strong>{{ t[1] }} - {{ t[3] }}</strong><br>
                    <small>{{ t[6] }} ({{ t[8] }} hr) | Rp {{ "{:,}".format(t[10]) }}</small><br>
                    <small style="color: #64748b;">{{ t[2] }} - <b>{{ t[11] }}</b></small>
                </div>
                <a href="/nota/{{ t[0] }}" class="btn btn-dark" style="width:auto; padding:8px 12px; font-size:0.85rem;">Lihat</a>
            </div>
            {% endfor %}
        </div>

    {% elif page == 'produk' %}
        <div class="card">
            <h3>Tambah Jenis Stroller</h3>
            <form method="POST" action="/tambah_stroller">
                <div class="form-group">
                    <label>Nama / Tipe Stroller</label>
                    <input type="text" name="nama" required placeholder="Contoh: Joie Pact Lite">
                </div>
                <div class="form-group">
                    <label>Harga Sewa per Hari (Rp)</label>
                    <input type="number" name="harga" required placeholder="30000">
                </div>
                <button type="submit" class="btn btn-primary">+ Tambah Stroller</button>
            </form>
        </div>
        <div class="card">
            <h3>Daftar Stroller Tersedia</h3>
            {% for s in strollers %}
            <div class="item-row">
                <div>
                    <strong>{{ s[1] }}</strong><br>
                    <small>Rp {{ "{:,}".format(s[2]) }} / hari</small>
                </div>
                <a href="/hapus_stroller/{{ s[0] }}" class="btn btn-danger" onclick="return confirm('Hapus stroller ini?')">Hapus</a>
            </div>
            {% endfor %}
        </div>

    {% elif page == 'setting' %}
        <div class="card">
            <h3>Pengaturan Toko & Nota</h3>
            <form method="POST" action="/simpan_setting">
                <div class="form-group">
                    <label>Nama Usaha / Toko</label>
                    <input type="text" name="nama_toko" value="{{ settings[1] }}" required>
                </div>
                <div class="form-group">
                    <label>Alamat Toko</label>
                    <input type="text" name="alamat" value="{{ settings[2] }}" required>
                </div>
                <div class="form-group">
                    <label>No. HP / WA Toko</label>
                    <input type="text" name="no_hp" value="{{ settings[3] }}" required>
                </div>
                <div class="form-group">
                    <label>Catatan Kaki (Footer Nota)</label>
                    <textarea name="footer_nota" rows="2">{{ settings[4] }}</textarea>
                </div>
                <button type="submit" class="btn btn-primary">Simpan Pengaturan</button>
            </form>
        </div>
    {% endif %}

    </div>

    <div class="nav">
        <a href="/" class="{{ 'active' if page=='kasir' else '' }}">🧾 Kasir</a>
        <a href="/riwayat" class="{{ 'active' if page=='riwayat' else '' }}">📋 Riwayat</a>
        <a href="/produk" class="{{ 'active' if page=='produk' else '' }}">🍼 Stroller</a>
        <a href="/setting" class="{{ 'active' if page=='setting' else '' }}">⚙️ Setting</a>
    </div>
</body>
</html>
"""

def get_settings():
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT * FROM settings WHERE id=1")
    res = c.fetchone()
    conn.close()
    return res

@app.route('/')
def index():
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT * FROM strollers")
    strollers = c.fetchall()
    conn.close()
    return render_template_string(HTML_TEMPLATE, page='kasir', settings=get_settings(), strollers=strollers)

@app.route('/buat_nota', methods=['POST'])
def buat_nota():
    nama_penyewa = request.form['nama_penyewa']
    wa_penyewa = request.form['wa_penyewa']
    jaminan = request.form['jaminan']
    stroller_id = request.form['stroller_id']
    lama_sewa = int(request.form['lama_sewa'])
    deposit = int(request.form['deposit'] or 0)
    status = request.form['status']

    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT nama, harga_per_hari FROM strollers WHERE id=?", (stroller_id,))
    stroller = c.fetchone()

    stroller_nama = stroller[0]
    harga_satuan = stroller[1]
    total = (harga_satuan * lama_sewa) + deposit
    tanggal = datetime.now().strftime("%d/%m/%Y %H:%M")
    no_nota = "STR-" + datetime.now().strftime("%y%m%d%H%M")

    c.execute('''INSERT INTO transaksi (no_nota, tanggal, nama_penyewa, wa_penyewa, jaminan, stroller_nama, harga_satuan, lama_sewa, deposit, total, status)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)''',
              (no_nota, tanggal, nama_penyewa, wa_penyewa, jaminan, stroller_nama, harga_satuan, lama_sewa, deposit, total, status))
    last_id = c.lastrowid
    conn.commit()
    conn.close()
    return redirect(url_for('lihat_nota', id=last_id))

@app.route('/nota/<int:id>')
def lihat_nota(id):
    settings = get_settings()
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT * FROM transaksi WHERE id=?", (id,))
    t = c.fetchone()
    conn.close()

    nota_str = f"""{settings[1].center(32)}
{settings[2].center(32)}
{('Telp: ' + settings[3]).center(32)}
--------------------------------
No Nota : {t[1]}
Tanggal : {t[2]}
Penyewa : {t[3]}
Jaminan : {t[5]}
--------------------------------
Item    : {t[6]}
Harga   : Rp {t[7]:,} x {t[8]} hr
Deposit : Rp {t[9]:,}
--------------------------------
TOTAL   : Rp {t[10]:,}
Status  : {t[11]}
--------------------------------
{settings[4]}"""

    wa_clean = t[4].strip().replace("-", "").replace(" ", "")
    if wa_clean.startswith("0"):
        wa_clean = "62" + wa_clean[1:]

    wa_encoded = urllib.parse.quote(f"```\n{nota_str}\n```")

    return render_template_string(HTML_TEMPLATE, page='nota', settings=settings, nota_str=nota_str, wa_clean=wa_clean, wa_encoded=wa_encoded)

@app.route('/riwayat')
def riwayat():
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT * FROM transaksi ORDER BY id DESC LIMIT 30")
    transaksi = c.fetchall()
    conn.close()
    return render_template_string(HTML_TEMPLATE, page='riwayat', settings=get_settings(), transaksi=transaksi)

@app.route('/produk')
def produk():
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("SELECT * FROM strollers")
    strollers = c.fetchall()
    conn.close()
    return render_template_string(HTML_TEMPLATE, page='produk', settings=get_settings(), strollers=strollers)

@app.route('/tambah_stroller', methods=['POST'])
def tambah_stroller():
    nama = request.form['nama']
    harga = int(request.form['harga'])
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("INSERT INTO strollers (nama, harga_per_hari) VALUES (?, ?)", (nama, harga))
    conn.commit()
    conn.close()
    return redirect(url_for('produk'))

@app.route('/hapus_stroller/<int:id>')
def hapus_stroller(id):
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("DELETE FROM strollers WHERE id=?", (id,))
    conn.commit()
    conn.close()
    return redirect(url_for('produk'))

@app.route('/setting')
def setting():
    return render_template_string(HTML_TEMPLATE, page='setting', settings=get_settings())

@app.route('/simpan_setting', methods=['POST'])
def simpan_setting():
    nama_toko = request.form['nama_toko']
    alamat = request.form['alamat']
    no_hp = request.form['no_hp']
    footer_nota = request.form['footer_nota']
    conn = sqlite3.connect(DB_NAME)
    c = conn.cursor()
    c.execute("UPDATE settings SET nama_toko=?, alamat=?, no_hp=?, footer_nota=? WHERE id=1",
    conn.commit()
    conn.close()
    return redirect(url_for('setting'))

if __name__ == '__main__':
    init_db()
    app.run(host='0.0.0.0', port=5000)           
