package id.kasir.stroller;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "stroller_nota.db";
    private static final int DB_VERSION = 2;

    public static final String TABLE_TRANSACTIONS = "transactions";
    public static final String TABLE_UNITS = "stroller_units";
    public static final String TABLE_PACKAGES = "rental_packages";

    public DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_TRANSACTIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "invoice_no TEXT,"
                + "customer_name TEXT,"
                + "customer_phone TEXT,"
                + "stroller_unit TEXT,"
                + "days INTEGER,"
                + "daily_rate INTEGER,"
                + "delivery_fee INTEGER DEFAULT 0,"
                + "total_amount INTEGER,"
                + "status TEXT,"
                + "late_fee INTEGER DEFAULT 0,"
                + "created_at TEXT"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_UNITS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "unit_name TEXT UNIQUE,"
                + "status TEXT,"
                + "daily_rate INTEGER"
                + ")");

        db.execSQL("CREATE TABLE " + TABLE_PACKAGES + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "package_name TEXT,"
                + "days INTEGER,"
                + "price INTEGER"
                + ")");

        seedDefaultData(db);
    }

    private void seedDefaultData(SQLiteDatabase db) {
        insertUnit(db, "Stroller Cabin Ringan", "READY", 35000);
        insertUnit(db, "Stroller Lipat One-Hand", "READY", 40000);
        insertUnit(db, "Stroller Bayi Reclining", "TERSEWA", 45000);

        insertPackage(db, "Paket Harian", 1, 35000);
        insertPackage(db, "Paket Mingguan (7 Hari)", 7, 210000);
        insertPackage(db, "Paket Bulanan (30 Hari)", 30, 650000);
    }

    private void insertUnit(SQLiteDatabase db, String name, String status, int rate) {
        ContentValues cv = new ContentValues();
        cv.put("unit_name", name);
        cv.put("status", status);
        cv.put("daily_rate", rate);
        db.insert(TABLE_UNITS, null, cv);
    }

    private void insertPackage(SQLiteDatabase db, String name, int days, int price) {
        ContentValues cv = new ContentValues();
        cv.put("package_name", name);
        cv.put("days", days);
        cv.put("price", price);
        db.insert(TABLE_PACKAGES, null, cv);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_TRANSACTIONS + " ADD COLUMN delivery_fee INTEGER DEFAULT 0");
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_PACKAGES + " ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "package_name TEXT,"
                    + "days INTEGER,"
                    + "price INTEGER"
                    + ")");
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_PACKAGES, null);
            int pkgCount = 0;
            if (c.moveToFirst()) pkgCount = c.getInt(0);
            c.close();
            if (pkgCount == 0) {
                insertPackage(db, "Paket Harian", 1, 35000);
                insertPackage(db, "Paket Mingguan (7 Hari)", 7, 210000);
                insertPackage(db, "Paket Bulanan (30 Hari)", 30, 650000);
            }
        } else {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_TRANSACTIONS);
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_UNITS);
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_PACKAGES);
            onCreate(db);
        }
    }

    public long insertTransaction(String invoiceNo, String customerName, String customerPhone,
                                  String strollerUnit, int days, int dailyRate, int deliveryFee,
                                  int totalAmount, String createdAt) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("invoice_no", invoiceNo);
        cv.put("customer_name", customerName);
        cv.put("customer_phone", customerPhone);
        cv.put("stroller_unit", strollerUnit);
        cv.put("days", days);
        cv.put("daily_rate", dailyRate);
        cv.put("delivery_fee", deliveryFee);
        cv.put("total_amount", totalAmount);
        cv.put("status", "AKTIF");
        cv.put("late_fee", 0);
        cv.put("created_at", createdAt);
        long id = db.insert(TABLE_TRANSACTIONS, null, cv);

        ContentValues unitCv = new ContentValues();
        unitCv.put("status", "TERSEWA");
        db.update(TABLE_UNITS, unitCv, "unit_name = ?", new String[]{strollerUnit});
        return id;
    }

    public boolean markReturned(long txId, int lateFee) {
        SQLiteDatabase db = this.getWritableDatabase();
        Cursor c = db.rawQuery("SELECT stroller_unit FROM " + TABLE_TRANSACTIONS + " WHERE id = ?",
                new String[]{String.valueOf(txId)});
        String unitName = null;
        if (c.moveToFirst()) {
            unitName = c.getString(0);
        }
        c.close();

        ContentValues cv = new ContentValues();
        cv.put("status", "SELESAI");
        cv.put("late_fee", lateFee);
        int updated = db.update(TABLE_TRANSACTIONS, cv, "id = ?", new String[]{String.valueOf(txId)});

        if (updated > 0 && unitName != null) {
            ContentValues unitCv = new ContentValues();
            unitCv.put("status", "READY");
            db.update(TABLE_UNITS, unitCv, "unit_name = ?", new String[]{unitName});
        }
        return updated > 0;
    }

    public void addUnit(String unitName, int dailyRate, String status) {
        SQLiteDatabase db = this.getWritableDatabase();
        String safeStatus = ("TERSEWA".equals(status)) ? "TERSEWA" : "READY";
        insertUnit(db, unitName, safeStatus, dailyRate);
    }

    public void updateUnit(long unitId, String unitName, int dailyRate, String status) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("unit_name", unitName);
        cv.put("daily_rate", dailyRate);
        cv.put("status", ("TERSEWA".equals(status)) ? "TERSEWA" : "READY");
        db.update(TABLE_UNITS, cv, "id = ?", new String[]{String.valueOf(unitId)});
    }

    public void deleteUnit(long unitId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_UNITS, "id = ?", new String[]{String.valueOf(unitId)});
    }

    public void setUnitStatus(long unitId, String status) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", ("TERSEWA".equals(status)) ? "TERSEWA" : "READY");
        db.update(TABLE_UNITS, cv, "id = ?", new String[]{String.valueOf(unitId)});
    }

    public void toggleUnitStatus(long unitId) {
        SQLiteDatabase db = this.getWritableDatabase();
        Cursor c = db.rawQuery("SELECT status FROM " + TABLE_UNITS + " WHERE id = ?",
                new String[]{String.valueOf(unitId)});
        if (c.moveToFirst()) {
            String current = c.getString(0);
            String next = "READY".equals(current) ? "TERSEWA" : "READY";
            ContentValues cv = new ContentValues();
            cv.put("status", next);
            db.update(TABLE_UNITS, cv, "id = ?", new String[]{String.valueOf(unitId)});
        }
        c.close();
    }

    public void addPackage(String packageName, int days, int price) {
        SQLiteDatabase db = this.getWritableDatabase();
        insertPackage(db, packageName, days, price);
    }

    public void updatePackage(long pkgId, String packageName, int days, int price) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("package_name", packageName);
        cv.put("days", days);
        cv.put("price", price);
        db.update(TABLE_PACKAGES, cv, "id = ?", new String[]{String.valueOf(pkgId)});
    }

    public void deletePackage(long pkgId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_PACKAGES, "id = ?", new String[]{String.valueOf(pkgId)});
    }

    public Cursor getAllTransactions() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_TRANSACTIONS + " ORDER BY id DESC", null);
    }

    public Cursor getActiveTransactions() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_TRANSACTIONS + " WHERE status = 'AKTIF' ORDER BY id DESC", null);
    }

    public Cursor getAllUnits() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_UNITS + " ORDER BY id ASC", null);
    }

    public Cursor getRentedOutUnits() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_UNITS + " WHERE status = 'TERSEWA' ORDER BY id ASC", null);
    }

    public Cursor getAllPackages() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.rawQuery("SELECT * FROM " + TABLE_PACKAGES + " ORDER BY id ASC", null);
    }

    public int countReadyUnits() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_UNITS + " WHERE status = 'READY'", null);
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }

    public int countRentedUnits() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_UNITS + " WHERE status = 'TERSEWA'", null);
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }

    public int countTotalUnits() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_UNITS, null);
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }
}
