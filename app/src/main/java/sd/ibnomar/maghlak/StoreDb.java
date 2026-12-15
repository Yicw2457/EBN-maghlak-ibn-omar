package sd.ibnomar.maghlak;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class StoreDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "ibn_omar_store.db";
    private static final int DB_VERSION = 5;

    StoreDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    String movementHistory(long productId) {
        StringBuilder text = new StringBuilder("حركة المخزون\n");
        try (Cursor c = getReadableDatabase().rawQuery("SELECT created_at,kind,quantity,stock_after,reference FROM inventory_movements WHERE product_id=? ORDER BY id DESC LIMIT 50",
                new String[]{String.valueOf(productId)})) {
            while (c.moveToNext()) text.append(c.getString(0)).append(" · ").append(c.getString(1))
                    .append(" · ").append(c.getDouble(2)).append(" · الرصيد ").append(c.getDouble(3))
                    .append(" · ").append(c.getString(4)).append('\n');
        }
        return text.toString();
    }

    private void validateProduct(String name, String unit, String alternateUnit, double factor, double stock,
                                 double purchase, double sale, double floor, double alert) {
        if (name.trim().isEmpty() || unit.trim().isEmpty()
                || !finite(factor) || !finite(stock) || !finite(purchase)
                || !finite(sale) || !finite(floor) || !finite(alert)
                || factor <= 0 || stock < 0 || purchase < 0 || sale < 0 || floor < 0 || alert < 0 || floor > sale
                || (!alternateUnit.trim().isEmpty() && alternateUnit.trim().equals(unit.trim())))
            throw new IllegalArgumentException("بيانات الصنف أو وحداته وأسعاره غير صحيحة");
    }

    private void requirePositive(double amount) {
        if (!finite(amount) || amount <= 0) throw new IllegalArgumentException("أدخل مبلغاً صحيحاً");
    }

    private boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    String statement(String table, long personId) {
        String type;
        if ("customers".equals(table)) type = "customer";
        else if ("suppliers".equals(table)) type = "supplier";
        else throw new IllegalArgumentException("Invalid statement type");
        StringBuilder text = new StringBuilder("كشف الحساب\n");
        try (Cursor c = getReadableDatabase().rawQuery("SELECT created_at,kind,note,amount FROM account_entries WHERE party_type=? AND party_id=? ORDER BY id DESC",
                new String[]{type, String.valueOf(personId)})) {
            while (c.moveToNext()) text.append(c.getString(0)).append(" · ").append(c.getString(1))
                    .append(" · ").append(c.getString(2)).append(" · ").append(money(c.getDouble(3))).append('\n');
        }
        return text.toString();
    }

    void updateUserPassword(String username, String passwordHash) {
        ContentValues v = new ContentValues(); v.put("password_hash", passwordHash);
        if (getWritableDatabase().update("users", v, "username=?", new String[]{username}) != 1)
            throw new IllegalArgumentException("الحساب غير موجود");
    }

    private void insertUser(SQLiteDatabase db, String username, String passwordHash, String role) {
        ContentValues v = new ContentValues(); v.put("username", username); v.put("password_hash", passwordHash); v.put("role", role);
        db.insertOrThrow("users", null, v);
    }

    private void accountEntry(SQLiteDatabase db, String partyType, long partyId, String kind, double amount, String note) {
        ContentValues v = new ContentValues(); v.put("party_type", partyType); v.put("party_id", partyId);
        v.put("kind", kind); v.put("amount", amount); v.put("note", note);
        db.insertOrThrow("account_entries", null, v);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE users (id INTEGER PRIMARY KEY, username TEXT UNIQUE NOT NULL, password_hash TEXT NOT NULL, role TEXT NOT NULL)");
        db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL DEFAULT '', brand TEXT NOT NULL DEFAULT '', code TEXT UNIQUE, unit TEXT NOT NULL DEFAULT 'قطعة', alternate_unit TEXT NOT NULL DEFAULT '', alternate_factor REAL NOT NULL DEFAULT 1, stock REAL NOT NULL DEFAULT 0, purchase_price REAL NOT NULL DEFAULT 0, sale_price REAL NOT NULL DEFAULT 0, min_price REAL NOT NULL DEFAULT 0, low_stock REAL NOT NULL DEFAULT 0, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE customers (id INTEGER PRIMARY KEY, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '', balance REAL NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE suppliers (id INTEGER PRIMARY KEY, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '', balance REAL NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE sales (id INTEGER PRIMARY KEY, invoice_no TEXT UNIQUE NOT NULL, customer_id INTEGER, total REAL NOT NULL, discount REAL NOT NULL, paid REAL NOT NULL, returned_credit REAL NOT NULL DEFAULT 0, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE sale_items (id INTEGER PRIMARY KEY, sale_id INTEGER NOT NULL, product_id INTEGER NOT NULL, quantity REAL NOT NULL, stock_quantity REAL NOT NULL, returned_quantity REAL NOT NULL DEFAULT 0, unit_price REAL NOT NULL, cost_price REAL NOT NULL, unit TEXT NOT NULL)");
        db.execSQL("CREATE TABLE purchases (id INTEGER PRIMARY KEY, invoice_no TEXT UNIQUE NOT NULL, supplier_id INTEGER, total REAL NOT NULL, paid REAL NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE purchase_items (id INTEGER PRIMARY KEY, purchase_id INTEGER NOT NULL, product_id INTEGER NOT NULL, quantity REAL NOT NULL, stock_quantity REAL NOT NULL, unit_cost REAL NOT NULL, unit TEXT NOT NULL)");
        db.execSQL("CREATE TABLE cash_entries (id INTEGER PRIMARY KEY, kind TEXT NOT NULL, amount REAL NOT NULL, note TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE price_history (id INTEGER PRIMARY KEY, product_id INTEGER NOT NULL, purchase_price REAL NOT NULL, sale_price REAL NOT NULL, changed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE returns (id INTEGER PRIMARY KEY, sale_item_id INTEGER NOT NULL, quantity REAL NOT NULL, amount REAL NOT NULL, cash_refund REAL NOT NULL, credit_reduction REAL NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE account_entries (id INTEGER PRIMARY KEY, party_type TEXT NOT NULL, party_id INTEGER NOT NULL, kind TEXT NOT NULL, amount REAL NOT NULL, note TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE inventory_movements (id INTEGER PRIMARY KEY, product_id INTEGER NOT NULL, kind TEXT NOT NULL, quantity REAL NOT NULL, stock_after REAL NOT NULL, reference TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        db.execSQL("CREATE TABLE sync_outbox (id INTEGER PRIMARY KEY, entity TEXT NOT NULL, entity_id INTEGER NOT NULL, operation TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, UNIQUE(entity, entity_id, operation))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE products ADD COLUMN alternate_unit TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE products ADD COLUMN alternate_factor REAL NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE sale_items ADD COLUMN stock_quantity REAL NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE purchase_items ADD COLUMN stock_quantity REAL NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE purchase_items ADD COLUMN unit TEXT NOT NULL DEFAULT 'قطعة'");
            db.execSQL("UPDATE sale_items SET stock_quantity=quantity");
            db.execSQL("UPDATE purchase_items SET stock_quantity=quantity");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE sales ADD COLUMN returned_credit REAL NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE sale_items ADD COLUMN returned_quantity REAL NOT NULL DEFAULT 0");
            db.execSQL("CREATE TABLE returns (id INTEGER PRIMARY KEY, sale_item_id INTEGER NOT NULL, quantity REAL NOT NULL, amount REAL NOT NULL, cash_refund REAL NOT NULL, credit_reduction REAL NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        }
        if (oldVersion < 4)
            db.execSQL("CREATE TABLE account_entries (id INTEGER PRIMARY KEY, party_type TEXT NOT NULL, party_id INTEGER NOT NULL, kind TEXT NOT NULL, amount REAL NOT NULL, note TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        if (oldVersion < 5)
            db.execSQL("CREATE TABLE inventory_movements (id INTEGER PRIMARY KEY, product_id INTEGER NOT NULL, kind TEXT NOT NULL, quantity REAL NOT NULL, stock_after REAL NOT NULL, reference TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
    }

    long addProduct(String name, String category, String brand, String code, String unit,
                    String alternateUnit, double alternateFactor, double stock, double purchase,
                    double sale, double floor, double alert) {
        validateProduct(name, unit, alternateUnit, alternateFactor, stock, purchase, sale, floor, alert);
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("name", name); v.put("category", category); v.put("brand", brand);
        v.put("code", code.isEmpty() ? null : code); v.put("unit", unit);
        v.put("alternate_unit", alternateUnit); v.put("alternate_factor", alternateFactor);
        v.put("stock", stock); v.put("purchase_price", purchase); v.put("sale_price", sale);
        v.put("min_price", floor); v.put("low_stock", alert);
        long id = db.insertOrThrow("products", null, v);
        recordPrice(db, id, purchase, sale);
        if (stock > 0) inventoryMovement(db, id, "رصيد افتتاحي", stock, stock, "إضافة صنف");
        queueSync(db, "products", id, "upsert");
        return id;
    }

    void updateProduct(long id, String name, String category, String brand, String code, String unit,
                       String alternateUnit, double alternateFactor, double stock, double purchase,
                       double sale, double floor, double alert) {
        validateProduct(name, unit, alternateUnit, alternateFactor, stock, purchase, sale, floor, alert);
        SQLiteDatabase db = getWritableDatabase();
        Product existing = product(db, id);
        if (existing.stock > 0 && !existing.unit.equals(unit))
            throw new IllegalArgumentException("لا يمكن تغيير وحدة المخزون الأساسية ما دامت الكمية موجودة");
        ContentValues v = new ContentValues();
        v.put("name", name); v.put("category", category); v.put("brand", brand);
        v.put("code", code.isEmpty() ? null : code); v.put("unit", unit);
        v.put("alternate_unit", alternateUnit); v.put("alternate_factor", alternateFactor);
        v.put("stock", stock); v.put("purchase_price", purchase); v.put("sale_price", sale);
        v.put("min_price", floor); v.put("low_stock", alert);
        if (db.update("products", v, "id=?", new String[]{String.valueOf(id)}) != 1)
            throw new IllegalStateException("الصنف غير موجود");
        if (Double.compare(existing.stock, stock) != 0)
            inventoryMovement(db, id, "تسوية جرد", stock - existing.stock, stock, "تعديل رصيد الصنف");
        recordPrice(db, id, purchase, sale);
        queueSync(db, "products", id, "upsert");
    }

    void deleteProduct(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (scalar(db, "SELECT COUNT(*) FROM sale_items WHERE product_id=" + id) > 0
                    || scalar(db, "SELECT COUNT(*) FROM purchase_items WHERE product_id=" + id) > 0)
                throw new IllegalStateException("لا يمكن حذف صنف له حركات مسجلة؛ احتفظ به للأرشيف");
            if (db.delete("products", "id=?", new String[]{String.valueOf(id)}) != 1)
                throw new IllegalStateException("الصنف غير موجود");
            queueSync(db, "products", id, "delete");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<Product> products(String query) {
        List<Product> result = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id,name,category,brand,code,unit,alternate_unit,alternate_factor,stock,purchase_price,sale_price,min_price,low_stock FROM products WHERE name LIKE ? OR COALESCE(code,'') LIKE ? ORDER BY name",
                new String[]{"%" + query + "%", "%" + query + "%"})) {
            while (c.moveToNext()) result.add(new Product(c));
        }
        return result;
    }

    long addPerson(String table, String name, String phone) {
        if (!table.equals("customers") && !table.equals("suppliers")) throw new IllegalArgumentException("Invalid person table");
        ContentValues v = new ContentValues(); v.put("name", name); v.put("phone", phone);
        return getWritableDatabase().insertOrThrow(table, null, v);
    }

    List<String[]> people(String table) {
        if (!table.equals("customers") && !table.equals("suppliers")) throw new IllegalArgumentException("Invalid person table");
        List<String[]> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,phone,balance FROM " + table + " ORDER BY name", null)) {
            while (c.moveToNext()) result.add(new String[]{c.getString(0), c.getString(1), c.getString(2), c.getString(3)});
        }
        return result;
    }

    void sell(long productId, double quantity, double unitPrice, double discount, double paid,
              Long customerId, String invoiceNo) {
        sell(productId, quantity, unitPrice, discount, paid, customerId, invoiceNo, null);
    }

    void sell(long productId, double quantity, double unitPrice, double discount, double paid,
              Long customerId, String invoiceNo, String selectedUnit) {
        sell(Collections.singletonList(new InvoiceLine(productId, quantity, unitPrice, selectedUnit)),
                discount, paid, customerId, invoiceNo);
    }

    void sell(List<InvoiceLine> lines, double discount, double paid, Long customerId, String invoiceNo) {
        if (lines.isEmpty()) throw new IllegalArgumentException("أضف صنفاً واحداً على الأقل");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            double subtotal = 0;
            for (InvoiceLine line : lines) {
                if (line.quantity <= 0 || line.unitPrice < 0) throw new IllegalArgumentException("تحقق من الكمية والسعر");
                subtotal += LedgerMath.invoiceTotal(line.quantity, line.unitPrice, 0);
            }
            double total = LedgerMath.invoiceTotal(1, subtotal, discount);
            double debt = LedgerMath.outstanding(total, paid);
            ContentValues sale = new ContentValues();
            sale.put("invoice_no", invoiceNo); if (customerId != null) sale.put("customer_id", customerId);
            sale.put("total", total); sale.put("discount", discount); sale.put("paid", paid);
            long saleId = db.insertOrThrow("sales", null, sale);
            for (InvoiceLine line : lines) {
                Product p = product(db, line.productId);
                String saleUnit = line.unit == null ? p.unit : line.unit;
                double factor = unitFactor(p, saleUnit);
                double baseQuantity = LedgerMath.stockQuantity(line.quantity, factor);
                if (line.unitPrice < p.minPrice * factor) throw new IllegalArgumentException("سعر البيع أقل من الحد الأدنى للصنف: " + p.name);
                if (p.stock < baseQuantity) throw new IllegalArgumentException("الكمية غير متوفرة في المخزون: " + p.name);
                ContentValues item = new ContentValues();
                item.put("sale_id", saleId); item.put("product_id", line.productId); item.put("quantity", line.quantity);
                item.put("stock_quantity", baseQuantity); item.put("unit_price", line.unitPrice);
                item.put("cost_price", p.purchasePrice * factor); item.put("unit", saleUnit);
                db.insertOrThrow("sale_items", null, item);
                adjustStock(db, line.productId, -baseQuantity, "بيع", invoiceNo);
            }
            if (paid > 0) cash(db, "sale", paid, "فاتورة " + invoiceNo);
            if (debt > 0 && customerId == null) throw new IllegalArgumentException("اختر الزبون عند البيع بالدين");
            if (customerId != null && debt > 0) {
                adjustBalance(db, "customers", customerId, debt);
                accountEntry(db, "customer", customerId, "sale", debt, "فاتورة " + invoiceNo);
            }
            queueSync(db, "sales", saleId, "upsert");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void buy(long productId, double quantity, double unitCost, double paid, Long supplierId, String invoiceNo) {
        buy(productId, quantity, unitCost, paid, supplierId, invoiceNo, null);
    }

    void buy(long productId, double quantity, double unitCost, double paid, Long supplierId,
             String invoiceNo, String selectedUnit) {
        buy(Collections.singletonList(new InvoiceLine(productId, quantity, unitCost, selectedUnit)),
                paid, supplierId, invoiceNo);
    }

    void buy(List<InvoiceLine> lines, double paid, Long supplierId, String invoiceNo) {
        if (lines.isEmpty()) throw new IllegalArgumentException("أضف صنفاً واحداً على الأقل");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            double total = 0;
            for (InvoiceLine line : lines) {
                if (line.quantity <= 0 || line.unitPrice < 0) throw new IllegalArgumentException("تحقق من الكمية والسعر");
                total += LedgerMath.invoiceTotal(line.quantity, line.unitPrice, 0);
            }
            total = LedgerMath.invoiceTotal(1, total, 0);
            double debt = LedgerMath.outstanding(total, paid);
            ContentValues purchase = new ContentValues();
            purchase.put("invoice_no", invoiceNo); if (supplierId != null) purchase.put("supplier_id", supplierId);
            purchase.put("total", total); purchase.put("paid", paid);
            long purchaseId = db.insertOrThrow("purchases", null, purchase);
            for (InvoiceLine line : lines) {
                Product p = product(db, line.productId);
                String purchaseUnit = line.unit == null ? p.unit : line.unit;
                double factor = unitFactor(p, purchaseUnit);
                double baseQuantity = LedgerMath.stockQuantity(line.quantity, factor);
                ContentValues item = new ContentValues(); item.put("purchase_id", purchaseId);
                item.put("product_id", line.productId); item.put("quantity", line.quantity);
                item.put("stock_quantity", baseQuantity); item.put("unit_cost", line.unitPrice); item.put("unit", purchaseUnit);
                db.insertOrThrow("purchase_items", null, item);
                adjustStock(db, line.productId, baseQuantity, "شراء", invoiceNo);
                double baseUnitCost = line.unitPrice / factor;
                ContentValues price = new ContentValues(); price.put("purchase_price", baseUnitCost);
                db.update("products", price, "id=?", new String[]{String.valueOf(line.productId)});
                recordPrice(db, line.productId, baseUnitCost, p.salePrice);
            }
            if (paid > 0) cash(db, "purchase", -paid, "فاتورة شراء " + invoiceNo);
            if (debt > 0 && supplierId == null) throw new IllegalArgumentException("اختر المورد عند الشراء بالدين");
            if (supplierId != null && debt > 0) {
                adjustBalance(db, "suppliers", supplierId, debt);
                accountEntry(db, "supplier", supplierId, "purchase", debt, "فاتورة شراء " + invoiceNo);
            }
            queueSync(db, "purchases", purchaseId, "upsert");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void collect(long customerId, double amount, String note) {
        requirePositive(amount);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            try (Cursor c = db.rawQuery("SELECT balance FROM customers WHERE id=?", new String[]{String.valueOf(customerId)})) {
                if (!c.moveToFirst()) throw new IllegalArgumentException("الزبون غير موجود");
                if (amount > c.getDouble(0)) throw new IllegalArgumentException("مبلغ التحصيل أكبر من الدين القائم");
            }
            adjustBalance(db, "customers", customerId, -amount);
            accountEntry(db, "customer", customerId, "collection", -amount, note);
            double remaining = amount;
            try (Cursor c = db.rawQuery("SELECT id,total,paid,returned_credit FROM sales WHERE customer_id=? ORDER BY id",
                    new String[]{String.valueOf(customerId)})) {
                while (remaining > 0 && c.moveToNext()) {
                    long saleId = c.getLong(0);
                    double debt = Math.max(0, c.getDouble(1) - c.getDouble(2) - c.getDouble(3));
                    double applied = Math.min(remaining, debt);
                    if (applied > 0) {
                        ContentValues payment = new ContentValues(); payment.put("paid", c.getDouble(2) + applied);
                        db.update("sales", payment, "id=?", new String[]{String.valueOf(saleId)});
                        queueSync(db, "sales", saleId, "upsert");
                        remaining -= applied;
                    }
                }
            }
            cash(db, "collection", amount, note);
            queueSync(db, "customers", customerId, "upsert");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void paySupplier(long supplierId, double amount, String note) {
        requirePositive(amount);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            try (Cursor c = db.rawQuery("SELECT balance FROM suppliers WHERE id=?", new String[]{String.valueOf(supplierId)})) {
                if (!c.moveToFirst()) throw new IllegalArgumentException("المورد غير موجود");
                if (amount > c.getDouble(0)) throw new IllegalArgumentException("مبلغ السداد أكبر من الدين القائم");
            }
            adjustBalance(db, "suppliers", supplierId, -amount);
            accountEntry(db, "supplier", supplierId, "payment", -amount, note);
            cash(db, "supplier_payment", -amount, note);
            queueSync(db, "suppliers", supplierId, "upsert");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void returnSaleItem(long saleItemId, double quantity) {
        requirePositive(quantity);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long saleId, productId, customerId;
            double sold, stockQty, returned, price, total, discount, paid, returnedCredit;
            try (Cursor c = db.rawQuery("SELECT i.sale_id,i.product_id,s.customer_id,i.quantity,i.stock_quantity,i.returned_quantity,i.unit_price,s.total,s.discount,s.paid,s.returned_credit FROM sale_items i JOIN sales s ON s.id=i.sale_id WHERE i.id=?",
                    new String[]{String.valueOf(saleItemId)})) {
                if (!c.moveToFirst()) throw new IllegalArgumentException("بند الفاتورة غير موجود");
                saleId=c.getLong(0); productId=c.getLong(1); customerId=c.isNull(2) ? -1 : c.getLong(2);
                sold=c.getDouble(3); stockQty=c.getDouble(4); returned=c.getDouble(5); price=c.getDouble(6);
                total=c.getDouble(7); discount=c.getDouble(8); paid=c.getDouble(9); returnedCredit=c.getDouble(10);
            }
            if (quantity > sold - returned) throw new IllegalArgumentException("الكمية أكبر من الكمية القابلة للإرجاع");
            double lineSubtotal = sold * price;
            double invoiceSubtotal = total + discount;
            double lineDiscount = invoiceSubtotal <= 0 ? 0 : discount * (lineSubtotal / invoiceSubtotal);
            double refund = LedgerMath.invoiceTotal(quantity, price, lineDiscount * (quantity / sold));
            double stockReturn = LedgerMath.stockQuantity(quantity, stockQty / sold);
            double debtReduction = 0;
            if (customerId >= 0) {
                double invoiceDebt = Math.max(0, total - paid - returnedCredit);
                try (Cursor c = db.rawQuery("SELECT balance FROM customers WHERE id=?", new String[]{String.valueOf(customerId)})) {
                    if (c.moveToFirst()) debtReduction = Math.min(refund, Math.min(invoiceDebt, c.getDouble(0)));
                }
            }
            double cashRefund = refund - debtReduction;
            ContentValues item = new ContentValues(); item.put("returned_quantity", returned + quantity);
            db.update("sale_items", item, "id=?", new String[]{String.valueOf(saleItemId)});
            adjustStock(db, productId, stockReturn, "مرتجع بيع", "فاتورة " + saleId);
            if (debtReduction > 0) {
                adjustBalance(db, "customers", customerId, -debtReduction);
                accountEntry(db, "customer", customerId, "return_credit", -debtReduction, "مرتجع فاتورة " + saleId);
                ContentValues credit = new ContentValues(); credit.put("returned_credit", returnedCredit + debtReduction);
                db.update("sales", credit, "id=?", new String[]{String.valueOf(saleId)});
                queueSync(db, "customers", customerId, "upsert");
            }
            if (cashRefund > 0) cash(db, "sales_return", -cashRefund, "مرتجع فاتورة " + saleId);
            ContentValues ret = new ContentValues(); ret.put("sale_item_id", saleItemId);
            ret.put("quantity", quantity); ret.put("amount", refund); ret.put("cash_refund", cashRefund);
            ret.put("credit_reduction", debtReduction);
            long returnId = db.insertOrThrow("returns", null, ret);
            queueSync(db, "returns", returnId, "upsert");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    List<SaleRecord> sales() {
        List<SaleRecord> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,invoice_no,total,created_at FROM sales ORDER BY id DESC", null)) {
            while (c.moveToNext()) result.add(new SaleRecord(c.getLong(0), c.getString(1), c.getDouble(2), c.getString(3)));
        }
        return result;
    }

    List<SaleItemRecord> saleItems(long saleId) {
        List<SaleItemRecord> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT i.id,p.name,i.quantity,i.returned_quantity,i.unit,i.unit_price FROM sale_items i JOIN products p ON p.id=i.product_id WHERE i.sale_id=?",
                new String[]{String.valueOf(saleId)})) {
            while (c.moveToNext()) result.add(new SaleItemRecord(c.getLong(0), c.getString(1), c.getDouble(2),
                    c.getDouble(3), c.getString(4), c.getDouble(5)));
        }
        return result;
    }

    String invoiceText(long saleId) {
        StringBuilder text = new StringBuilder();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT invoice_no,created_at,total,discount,paid,returned_credit FROM sales WHERE id=?",
                new String[]{String.valueOf(saleId)})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("الفاتورة غير موجودة");
            text.append("مغلق ابن عمر\nفاتورة بيع: ").append(c.getString(0))
                    .append("\nالتاريخ: ").append(c.getString(1))
                    .append("\nالإجمالي: ").append(money(c.getDouble(2)))
                    .append("\nالخصم: ").append(money(c.getDouble(3)))
                    .append("\nالمدفوع: ").append(money(c.getDouble(4)))
                    .append("\nالمتبقي: ").append(money(c.getDouble(2)-c.getDouble(4)-c.getDouble(5))).append("\n\nالأصناف:\n");
        }
        for (SaleItemRecord item : saleItems(saleId))
            text.append(item.name).append(" — ").append(item.quantity-item.returned).append(" ").append(item.unit)
                    .append(" × ").append(money(item.price)).append(" = ")
                    .append(money((item.quantity-item.returned)*item.price)).append("\n");
        return text.toString();
    }

    String reportCsv() {
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("القسم;المعرف;الاسم أو البيان;الكمية;الوحدة;المبلغ;التاريخ\n");
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id,name,stock,unit,purchase_price,updated_at FROM products ORDER BY name", null)) {
            while (c.moveToNext()) csv.append("مخزون;").append(c.getLong(0)).append(';').append(csv(c.getString(1)))
                    .append(';').append(c.getDouble(2)).append(';').append(csv(c.getString(3))).append(';')
                    .append(c.getDouble(4)).append(';').append(csv(c.getString(5))).append('\n');
        }
        try (Cursor c = db.rawQuery("SELECT id,invoice_no,total,created_at FROM sales ORDER BY id", null)) {
            while (c.moveToNext()) csv.append("مبيعات;").append(c.getLong(0)).append(';').append(csv(c.getString(1)))
                    .append(";;;").append(c.getDouble(2)).append(';').append(csv(c.getString(3))).append('\n');
        }
        for (String table : new String[]{"customers", "suppliers"}) {
            String group = table.equals("customers") ? "زبائن" : "موردون";
            try (Cursor c = db.rawQuery("SELECT id,name,balance FROM " + table + " ORDER BY name", null)) {
                while (c.moveToNext()) csv.append(group).append(';').append(c.getLong(0)).append(';')
                        .append(csv(c.getString(1))).append(";;;").append(c.getDouble(2)).append(";\n");
            }
        }
        try (Cursor c = db.rawQuery("SELECT id,kind,note,amount,created_at FROM cash_entries ORDER BY id", null)) {
            while (c.moveToNext()) csv.append("خزنة;").append(c.getLong(0)).append(';')
                    .append(csv(c.getString(2))).append(";;;").append(c.getDouble(3)).append(';')
                    .append(csv(c.getString(4))).append('\n');
        }
        return csv.toString();
    }

    String reports() {
        SQLiteDatabase db = getReadableDatabase();
        double salesTotal = scalarDouble(db, "SELECT COALESCE(SUM(total),0) FROM sales") -
                scalarDouble(db, "SELECT COALESCE(SUM(amount),0) FROM returns");
        double cost = scalarDouble(db, "SELECT COALESCE(SUM((quantity-returned_quantity)*cost_price),0) FROM sale_items");
        double expenses = scalarDouble(db, "SELECT COALESCE(-SUM(amount),0) FROM cash_entries WHERE kind='expense'");
        double purchases = scalarDouble(db, "SELECT COALESCE(SUM(total),0) FROM purchases");
        double stockValue = scalarDouble(db, "SELECT COALESCE(SUM(stock*purchase_price),0) FROM products");
        return "إجمالي المبيعات: " + money(salesTotal) +
                "\nتكلفة البضاعة المباعة: " + money(cost) +
                "\nالربح الإجمالي التقديري: " + money(salesTotal - cost) +
                "\nالمصروفات: " + money(expenses) +
                "\nالربح بعد المصروفات: " + money(salesTotal - cost - expenses) +
                "\nالمشتريات: " + money(purchases) +
                "\nقيمة المخزون بالتكلفة: " + money(stockValue);
    }

    String periodSalesReport(String period) {
        String where;
        if ("day".equals(period)) where = "date(created_at,'localtime')=date('now','localtime')";
        else if ("month".equals(period)) where = "strftime('%Y-%m',created_at,'localtime')=strftime('%Y-%m','now','localtime')";
        else if ("year".equals(period)) where = "strftime('%Y',created_at,'localtime')=strftime('%Y','now','localtime')";
        else throw new IllegalArgumentException("Invalid report period");
        SQLiteDatabase db = getReadableDatabase();
        double gross = scalarDouble(db, "SELECT COALESCE(SUM(total),0) FROM sales WHERE " + where);
        double returnsTotal = scalarDouble(db, "SELECT COALESCE(SUM(r.amount),0) FROM returns r JOIN sale_items i ON i.id=r.sale_item_id JOIN sales s ON s.id=i.sale_id WHERE " +
                where.replace("created_at", "s.created_at"));
        long count = scalar(db, "SELECT COUNT(*) FROM sales WHERE " + where);
        return "عدد الفواتير: " + count + "\nصافي المبيعات: " + money(gross - returnsTotal);
    }

    void addExpense(double amount, String note) {
        requirePositive(amount);
        SQLiteDatabase db = getWritableDatabase();
        cash(db, "expense", -amount, note);
        queueSync(db, "cash_entries", lastId(db, "cash_entries"), "upsert");
    }

    void recordCashMovement(boolean deposit, double amount, String note) {
        requirePositive(amount);
        SQLiteDatabase db = getWritableDatabase();
        cash(db, deposit ? "deposit" : "withdrawal", deposit ? amount : -amount, note);
        queueSync(db, "cash_entries", lastId(db, "cash_entries"), "upsert");
    }

    String dashboard() {
        SQLiteDatabase db = getReadableDatabase();
        return "الأصناف: " + scalar(db, "SELECT COUNT(*) FROM products") +
                "\nمبيعات اليوم: " + money(scalarDouble(db, "SELECT COALESCE(SUM(total),0) FROM sales WHERE date(created_at,'localtime')=date('now','localtime')")) +
                "\nديون الزبائن: " + money(scalarDouble(db, "SELECT COALESCE(SUM(balance),0) FROM customers")) +
                "\nديون الموردين: " + money(scalarDouble(db, "SELECT COALESCE(SUM(balance),0) FROM suppliers")) +
                "\nرصيد الخزنة: " + money(scalarDouble(db, "SELECT COALESCE(SUM(amount),0) FROM cash_entries"));
    }

    void addUser(String username, String passwordHash, String role) {
        ContentValues v = new ContentValues(); v.put("username", username); v.put("password_hash", passwordHash); v.put("role", role);
        getWritableDatabase().insertOrThrow("users", null, v);
    }

    void createInitialUsers(String managerHash, String cashierHash, String stockHash) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (scalar(db, "SELECT COUNT(*) FROM users") != 0) throw new IllegalStateException("الحسابات معدّة مسبقاً");
            insertUser(db, "admin", managerHash, "manager");
            insertUser(db, "cashier", cashierHash, "cashier");
            insertUser(db, "stockkeeper", stockHash, "stock");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    boolean hasUsers() { return scalar(getReadableDatabase(), "SELECT COUNT(*) FROM users") > 0; }

    String passwordHashFor(String username) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT password_hash FROM users WHERE username=?", new String[]{username})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    String roleFor(String username) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT role FROM users WHERE username=?", new String[]{username})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    private void adjustStock(SQLiteDatabase db, long id, double delta, String kind, String reference) {
        db.execSQL("UPDATE products SET stock=stock+? WHERE id=?", new Object[]{delta, id});
        Product updated = product(db, id);
        inventoryMovement(db, id, kind, delta, updated.stock, reference);
        queueSync(db, "products", id, "upsert");
    }

    private void inventoryMovement(SQLiteDatabase db, long productId, String kind, double quantity, double stockAfter, String reference) {
        ContentValues v = new ContentValues(); v.put("product_id", productId); v.put("kind", kind);
        v.put("quantity", quantity); v.put("stock_after", stockAfter); v.put("reference", reference);
        db.insertOrThrow("inventory_movements", null, v);
    }

    private void adjustBalance(SQLiteDatabase db, String table, long id, double delta) {
        if (!table.equals("customers") && !table.equals("suppliers")) throw new IllegalArgumentException("Invalid balance table");
        db.execSQL("UPDATE " + table + " SET balance=balance+? WHERE id=?", new Object[]{delta, id});
    }

    private Product product(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery("SELECT id,name,category,brand,code,unit,alternate_unit,alternate_factor,stock,purchase_price,sale_price,min_price,low_stock FROM products WHERE id=?", new String[]{String.valueOf(id)})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("الصنف غير موجود");
            return new Product(c);
        }
    }

    private double unitFactor(Product product, String unit) {
        if (product.unit.equals(unit)) return 1;
        if (!product.alternateUnit.isEmpty() && product.alternateUnit.equals(unit)) return product.alternateFactor;
        throw new IllegalArgumentException("وحدة البيع أو الشراء غير معرفة لهذا الصنف");
    }

    private void cash(SQLiteDatabase db, String kind, double amount, String note) {
        ContentValues v = new ContentValues(); v.put("kind", kind); v.put("amount", amount); v.put("note", note);
        db.insertOrThrow("cash_entries", null, v);
    }

    private void recordPrice(SQLiteDatabase db, long id, double purchase, double sale) {
        ContentValues v = new ContentValues(); v.put("product_id", id); v.put("purchase_price", purchase); v.put("sale_price", sale);
        db.insertOrThrow("price_history", null, v);
    }

    private void queueSync(SQLiteDatabase db, String entity, long id, String operation) {
        ContentValues v = new ContentValues(); v.put("entity", entity); v.put("entity_id", id); v.put("operation", operation);
        db.insertWithOnConflict("sync_outbox", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private long lastId(SQLiteDatabase db, String table) {
        try (Cursor c = db.rawQuery("SELECT last_insert_rowid()", null)) { return c.moveToFirst() ? c.getLong(0) : 0; }
    }

    private long scalar(SQLiteDatabase db, String query) {
        try (Cursor c = db.rawQuery(query, null)) { return c.moveToFirst() ? c.getLong(0) : 0; }
    }

    private double scalarDouble(SQLiteDatabase db, String query) {
        try (Cursor c = db.rawQuery(query, null)) { return c.moveToFirst() ? c.getDouble(0) : 0; }
    }

    private String money(double value) { return String.format(java.util.Locale.US, "%.2f ج.س", value); }

    private String csv(String value) {
        if (value == null) return "";
        return "\"" + value.replace("\"", "\"\"").replace("\n", " ") + "\"";
    }

    static final class Product {
        final long id;
        final String name, category, brand, code, unit, alternateUnit;
        final double alternateFactor, stock, purchasePrice, salePrice, minPrice, lowStock;
        Product(Cursor c) {
            id=c.getLong(0); name=c.getString(1); category=c.getString(2); brand=c.getString(3);
            code=c.getString(4); unit=c.getString(5); alternateUnit=c.getString(6); alternateFactor=c.getDouble(7);
            stock=c.getDouble(8); purchasePrice=c.getDouble(9); salePrice=c.getDouble(10);
            minPrice=c.getDouble(11); lowStock=c.getDouble(12);
        }
        String display() { return name + " · " + stock + " " + unit +
                (alternateUnit.isEmpty() ? "" : " (" + alternateFactor + " " + unit + "/" + alternateUnit + ")") +
                " · " + salePrice + " ج.س"; }
    }

    static final class InvoiceLine {
        final long productId;
        final double quantity, unitPrice;
        final String unit;
        InvoiceLine(long productId, double quantity, double unitPrice, String unit) {
            this.productId = productId; this.quantity = quantity; this.unitPrice = unitPrice; this.unit = unit;
        }
    }

    static final class SaleRecord {
        final long id;
        final String invoiceNo, createdAt;
        final double total;
        SaleRecord(long id, String invoiceNo, double total, String createdAt) {
            this.id=id; this.invoiceNo=invoiceNo; this.total=total; this.createdAt=createdAt;
        }
    }

    static final class SaleItemRecord {
        final long id;
        final String name, unit;
        final double quantity, returned, price;
        SaleItemRecord(long id, String name, double quantity, double returned, String unit, double price) {
            this.id=id; this.name=name; this.quantity=quantity; this.returned=returned; this.unit=unit; this.price=price;
        }
        String display() { return name + " · " + (quantity-returned) + " " + unit + " قابل للإرجاع · " + price + " ج.س"; }
    }
}
