package sd.ibnomar.maghlak;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.Html;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.print.PrintManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class MainActivity extends Activity {
    private static final int REQUEST_BACKUP = 201;
    private static final int REQUEST_RESTORE = 202;
    private static final int REQUEST_CSV = 203;
    private static final int REQUEST_PDF = 204;
    private StoreDb db;
    private LinearLayout root, content, nav;
    private String role;
    private String currentScreen = "home";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        db = new StoreDb(this);
        showLogin();
    }

    private void scanBarcode(EditText destination) {
        GmsBarcodeScanning.getClient(this).startScan()
                .addOnSuccessListener((Barcode barcode) -> {
                    if (barcode.getRawValue() == null || barcode.getRawValue().trim().isEmpty())
                        toast("لم يتم العثور على قيمة باركود");
                    else destination.setText(barcode.getRawValue());
                })
                .addOnFailureListener(error -> toast("تعذر تشغيل ماسح الباركود: " + error.getLocalizedMessage()));
    }

    @Override protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }

    private void showLogin() {
        if (!db.hasUsers()) {
            setupUsers();
            return;
        }
        LinearLayout form = column();
        form.addView(title("مغلق ابن عمر"));
        form.addView(label("اسم المستخدم"));
        EditText username = field("admin");
        form.addView(username);
        form.addView(label("كلمة المرور"));
        EditText password = field("");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(password);
        Button enter = button("دخول");
        form.addView(enter);
        setPage(form);
        enter.setOnClickListener(v -> {
            String account = username.getText().toString().trim();
            String authenticated = db.roleFor(account);
            String storedHash = db.passwordHashFor(account);
            if (authenticated == null || !passwordMatches(password.getText().toString(), storedHash)) {
                toast("اسم المستخدم أو كلمة المرور غير صحيحة");
            } else {
                role = authenticated;
                showApp();
            }
        });
    }

    private void setupUsers() {
        LinearLayout form = column();
        form.addView(title("إعداد حسابات الموظفين"));
        form.addView(label("أنشئ كلمة مرور لكل حساب. أسماء الحسابات ثابتة لتسهيل الاستخدام."));
        EditText admin = passwordField("كلمة مرور المدير");
        EditText cashier = passwordField("كلمة مرور الكاشير");
        EditText stock = passwordField("كلمة مرور أمين المخزن");
        form.addView(admin); form.addView(cashier); form.addView(stock);
        Button save = button("حفظ الحسابات");
        form.addView(save);
        setPage(form);
        save.setOnClickListener(v -> {
            if (admin.length() < 8 || cashier.length() < 8 || stock.length() < 8) {
                toast("يجب أن تتكون كل كلمة مرور من 8 أحرف على الأقل");
                return;
            }
            try {
                db.createInitialUsers(passwordHash(admin.getText().toString()),
                        passwordHash(cashier.getText().toString()),
                        passwordHash(stock.getText().toString()));
                role = "manager";
                showApp();
            } catch (Exception e) {
                toast(errorMessage(e));
            }
        });
    }

    private void showApp() {
        root = column();
        root.setPadding(16, 16, 16, 16);
        TextView heading = title("مغلق ابن عمر");
        root.addView(heading);
        TextView who = label(roleLabel(role) + " · الجنيه السوداني");
        root.addView(who);
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        ScrollView navScroll = new ScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.addView(nav);
        root.addView(navScroll);
        content = column();
        ScrollView pageScroll = new ScrollView(this);
        pageScroll.addView(content);
        root.addView(pageScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        Button logout = button("تسجيل الخروج");
        root.addView(logout);
        logout.setOnClickListener(v -> { role = null; showLogin(); });
        setPage(root);
        addNav("لوحة التحكم", "home", "all");
        addNav("الأصناف", "products", "stock");
        addNav("المبيعات", "sales", "cashier");
        addNav("فواتير البيع", "invoices", "cashier");
        addNav("المشتريات", "purchases", "stock");
        addNav("الزبائن", "customers", "cashier");
        addNav("الموردون", "suppliers", "stock");
        addNav("المرتجعات", "returns", "cashier");
        addNav("التقارير", "reports", "manager");
        addNav("الخزنة", "cashbox", "manager");
        addNav("المصروفات", "expenses", "manager");
        addNav("الموظفون", "employees", "manager");
        addNav("الإعدادات", "settings", "manager");
        open("home");
    }

    private void addNav(String text, String screen, String permission) {
        if (!can(permission)) return;
        Button b = button(text);
        nav.addView(b);
        b.setOnClickListener(v -> open(screen));
    }

    private boolean can(String permission) {
        if ("all".equals(permission)) return role != null;
        if ("manager".equals(role)) return true;
        if ("cashier".equals(role)) return permission.equals("cashier");
        return "stock".equals(role) && permission.equals("stock");
    }

    private void open(String screen) {
        String permission = screen.equals("products") || screen.equals("purchases") || screen.equals("suppliers") ? "stock" :
                screen.equals("sales") || screen.equals("invoices") || screen.equals("customers") || screen.equals("returns") ? "cashier" : "manager";
        if (screen.equals("home")) permission = "all";
        if (!can(permission)) { toast("ليست لديك صلاحية لهذا القسم"); return; }
        currentScreen = screen;
        content.removeAllViews();
        switch (screen) {
            case "home": showDashboard(); break;
            case "products": showProducts(); break;
            case "sales": showTransaction(true); break;
            case "invoices": showInvoices(); break;
            case "purchases": showTransaction(false); break;
            case "customers": showPeople("customers"); break;
            case "suppliers": showPeople("suppliers"); break;
            case "returns": showReturns(); break;
            case "reports": showReports(); break;
            case "settings": showSettings(); break;
            case "cashbox": showCashbox(); break;
            case "expenses": showExpenses(); break;
            case "employees": showEmployees(); break;
        }
    }

    private void showDashboard() {
        content.addView(title("لوحة التحكم"));
        content.addView(label(db.dashboard()));
        content.addView(label("قاعدة البيانات محلية وتعمل دون إنترنت."));
    }

    private void showProducts() {
        content.addView(title("الأصناف والبضاعة"));
        EditText search = field("بحث بالاسم أو الكود");
        content.addView(search);
        Button add = button("إضافة صنف");
        content.addView(add);
        LinearLayout results = column();
        content.addView(results);
        Runnable refresh = () -> {
            results.removeAllViews();
            for (StoreDb.Product p : db.products(search.getText().toString().trim())) {
                Button row = button(p.display() + (p.stock <= p.lowStock ? " · مخزون منخفض" : ""));
                results.addView(row);
                row.setOnClickListener(v -> productDialog(p));
                row.setOnLongClickListener(v -> {
                    if (!can("stock")) { toast("ليست لديك صلاحية"); return true; }
                    new AlertDialog.Builder(this).setTitle(p.name)
                            .setItems(new String[]{"تعديل", "حذف"}, (d, which) -> {
                                if (which == 0) editProduct(p);
                                else new AlertDialog.Builder(this).setMessage("حذف الصنف؟")
                                        .setNegativeButton("إلغاء", null)
                                        .setPositiveButton("حذف", (confirm, x) -> {
                                            try { db.deleteProduct(p.id); open("products"); }
                                            catch (Exception e) { toast(errorMessage(e)); }
                                        }).show();
                            }).show();
                    return true;
                });
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { refresh.run(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        add.setOnClickListener(v -> editProduct(null));
        refresh.run();
    }

    private void productDialog(StoreDb.Product p) {
        String details = "التصنيف: " + p.category + "\nالماركة: " + p.brand + "\nالكود: " + p.code +
                "\nالكمية: " + p.stock + " " + p.unit + "\nسعر الشراء: " + p.purchasePrice +
                "\nسعر البيع: " + p.salePrice + "\nأقل سعر: " + p.minPrice +
                "\n\n" + db.movementHistory(p.id);
        new AlertDialog.Builder(this).setTitle(p.name).setMessage(details)
                .setPositiveButton("تعديل", (d, w) -> editProduct(p)).setNegativeButton("إغلاق", null).show();
    }

    private void editProduct(StoreDb.Product p) {
        LinearLayout form = column();
        EditText name = fieldValue("اسم الصنف", p == null ? "" : p.name);
        EditText category = fieldValue("التصنيف", p == null ? "" : p.category);
        EditText brand = fieldValue("الشركة أو الماركة", p == null ? "" : p.brand);
        EditText code = fieldValue("كود الصنف أو الباركود", p == null ? "" : safe(p.code));
        EditText unit = fieldValue("وحدة القياس (متر، لفة، ماسورة...)", p == null ? "قطعة" : p.unit);
        EditText alternateUnit = fieldValue("وحدة بديلة (اتركها فارغة إن لم توجد)", p == null ? "" : p.alternateUnit);
        EditText alternateFactor = numberField("كمية الوحدة الأساسية داخل الوحدة البديلة (مثال: 100 متر/لفة)", p == null ? "1" : String.valueOf(p.alternateFactor));
        EditText stock = numberField("الكمية الحالية", p == null ? "0" : String.valueOf(p.stock));
        EditText purchase = numberField("سعر الشراء", p == null ? "0" : String.valueOf(p.purchasePrice));
        EditText sale = numberField("سعر البيع", p == null ? "0" : String.valueOf(p.salePrice));
        EditText floor = numberField("أقل سعر مسموح", p == null ? "0" : String.valueOf(p.minPrice));
        EditText alert = numberField("حد تنبيه المخزون", p == null ? "0" : String.valueOf(p.lowStock));
        for (EditText e : new EditText[]{name, category, brand, code}) form.addView(e);
        Button scan = button("مسح الباركود بالكاميرا");
        form.addView(scan);
        for (EditText e : new EditText[]{unit, alternateUnit, alternateFactor, stock, purchase, sale, floor, alert}) form.addView(e);
        scan.setOnClickListener(v -> scanBarcode(code));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(p == null ? "إضافة صنف" : "تعديل صنف")
                .setView(form).setNegativeButton("إلغاء", null).setPositiveButton("حفظ", null).create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (name.length() == 0 || unit.length() == 0) { toast("اسم الصنف ووحدة القياس مطلوبان"); return; }
            try {
                double quantity = parse(stock), buy = parse(purchase), sell = parse(sale);
                double min = parse(floor), low = parse(alert), factor = parse(alternateFactor);
                if (quantity < 0 || buy < 0 || sell < 0 || min < 0 || low < 0 || min > sell || factor <= 0)
                    throw new IllegalArgumentException("تحقق من الكميات والأسعار");
                String alt = text(alternateUnit);
                if (!alt.isEmpty() && alt.equals(text(unit))) throw new IllegalArgumentException("الوحدة البديلة يجب أن تكون مختلفة");
                if (p == null) db.addProduct(text(name), text(category), text(brand), text(code), text(unit), alt, factor, quantity, buy, sell, min, low);
                else db.updateProduct(p.id, text(name), text(category), text(brand), text(code), text(unit), alt, factor, quantity, buy, sell, min, low);
                dialog.dismiss(); open("products");
            } catch (Exception e) { toast(errorMessage(e)); }
        }));
        dialog.show();
    }

    private void showTransaction(boolean sale) {
        content.addView(title(sale ? "فاتورة بيع" : "فاتورة شراء"));
        List<StoreDb.Product> products = db.products("");
        if (products.isEmpty()) { content.addView(label("أضف صنفاً إلى المخزون أولاً.")); return; }
        LinearLayout linesContainer = column();
        content.addView(label("أصناف الفاتورة"));
        content.addView(linesContainer);
        ArrayList<InvoiceLineInput> lines = new ArrayList<>();
        Button addLine = button("إضافة صنف للفاتورة");
        content.addView(addLine);
        Runnable add = () -> {
            InvoiceLineInput line = new InvoiceLineInput(products, sale, lines);
            lines.add(line);
            linesContainer.addView(line.view);
        };
        add.run();
        addLine.setOnClickListener(v -> add.run());
        List<String[]> persons = db.people(sale ? "customers" : "suppliers");
        ArrayList<String> names = new ArrayList<>(); names.add("بدون " + (sale ? "زبون" : "مورد"));
        for (String[] person : persons) names.add(person[1] + " · " + person[3] + " ج.س");
        content.addView(label(sale ? "الزبون (اختياري)" : "المورد (اختياري)"));
        android.widget.Spinner personSelect = spinner(names);
        content.addView(personSelect);
        EditText discount = sale ? numberField("الخصم على الفاتورة", "0") : null;
        if (sale) content.addView(discount);
        EditText paid = numberField("المبلغ المدفوع الآن", "0");
        content.addView(paid);
        Button save = button(sale ? "اعتماد البيع" : "اعتماد الشراء");
        content.addView(save);
        save.setOnClickListener(v -> {
            try {
                ArrayList<StoreDb.InvoiceLine> invoiceLines = new ArrayList<>();
                for (InvoiceLineInput line : lines) invoiceLines.add(line.toInvoiceLine());
                double cut = sale ? parse(discount) : 0, pay = parse(paid);
                String invoice = (sale ? "S-" : "P-") + System.currentTimeMillis();
                Long personId = null;
                int personIndex = personSelect.getSelectedItemPosition();
                if (personIndex > 0) personId = Long.parseLong(persons.get(personIndex - 1)[0]);
                if (sale) db.sell(invoiceLines, cut, pay, personId, invoice);
                else db.buy(invoiceLines, pay, personId, invoice);
                toast("تم حفظ الفاتورة " + invoice);
                open("home");
            } catch (Exception e) { toast(errorMessage(e)); }
        });
    }

    private final class InvoiceLineInput {
        final LinearLayout view = column();
        final ArrayList<StoreDb.Product> products;
        final ArrayList<String> units = new ArrayList<>();
        final android.widget.Spinner productSelect, unitSelect;
        final ArrayAdapter<String> unitAdapter;
        final EditText quantity, price;
        final boolean sale;
        final ArrayList<InvoiceLineInput> lineModels;

        InvoiceLineInput(List<StoreDb.Product> available, boolean isSale, ArrayList<InvoiceLineInput> lineModels) {
            products = new ArrayList<>(available);
            sale = isSale;
            this.lineModels = lineModels;
            ArrayList<String> labels = new ArrayList<>();
            for (StoreDb.Product product : products) labels.add(product.display());
            productSelect = spinner(labels);
            units.add(products.get(0).unit);
            if (!products.get(0).alternateUnit.isEmpty()) units.add(products.get(0).alternateUnit);
            unitAdapter = new ArrayAdapter<>(MainActivity.this, android.R.layout.simple_spinner_item, units);
            unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            unitSelect = new android.widget.Spinner(MainActivity.this);
            unitSelect.setAdapter(unitAdapter);
            quantity = numberField("الكمية", "1");
            StoreDb.Product first = products.get(0);
            price = numberField(sale ? "سعر الوحدة" : "تكلفة الوحدة",
                    String.valueOf(sale ? first.salePrice : first.purchasePrice));
            Button remove = button("إزالة الصنف");
            view.addView(productSelect); view.addView(unitSelect); view.addView(quantity); view.addView(price); view.addView(remove);
            unitSelect.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                public void onItemSelected(android.widget.AdapterView<?> a, View v, int position, long id) {
                    if (units.isEmpty()) return;
                    StoreDb.Product selected = products.get(productSelect.getSelectedItemPosition());
                    double factor = position == 0 ? 1 : selected.alternateFactor;
                    price.setText(String.valueOf((sale ? selected.salePrice : selected.purchasePrice) * factor));
                }
                public void onNothingSelected(android.widget.AdapterView<?> a) {}
            });
            productSelect.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                public void onItemSelected(android.widget.AdapterView<?> a, View v, int position, long id) {
                    StoreDb.Product selected = products.get(position);
                    units.clear(); units.add(selected.unit);
                    if (!selected.alternateUnit.isEmpty()) units.add(selected.alternateUnit);
                    unitAdapter.notifyDataSetChanged();
                    unitSelect.setSelection(0);
                    price.setText(String.valueOf(sale ? selected.salePrice : selected.purchasePrice));
                }
                public void onNothingSelected(android.widget.AdapterView<?> a) {}
            });
            remove.setOnClickListener(v -> {
                if (lineModels.size() > 1) {
                    ((LinearLayout) view.getParent()).removeView(view);
                    lineModels.remove(this);
                } else toast("يجب أن تحتوي الفاتورة على صنف واحد على الأقل");
            });
        }

        StoreDb.InvoiceLine toInvoiceLine() {
            StoreDb.Product selected = products.get(productSelect.getSelectedItemPosition());
            return new StoreDb.InvoiceLine(selected.id, parse(quantity), parse(price),
                    units.get(unitSelect.getSelectedItemPosition()));
        }
    }

    private void showPeople(String table) {
        boolean customers = table.equals("customers");
        content.addView(title(customers ? "الزبائن والديون" : "الموردون"));
        Button add = button(customers ? "إضافة زبون" : "إضافة مورد");
        content.addView(add);
        add.setOnClickListener(v -> addPerson(table));
        for (String[] person : db.people(table)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView detail = label(person[1] + " · " + person[2] + "\nالرصيد: " + person[3] + " ج.س");
            row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
            detail.setOnClickListener(v -> showStatement(table, person));
            if (customers) {
                Button collect = button("تحصيل");
                row.addView(collect);
                collect.setOnClickListener(v -> collectDialog(person));
            } else {
                Button pay = button("سداد");
                row.addView(pay);
                pay.setEnabled(Double.parseDouble(person[3]) > 0);
                pay.setOnClickListener(v -> supplierPaymentDialog(person));
            }
            content.addView(row);
        }
    }

    private void addPerson(String table) {
        boolean customer = table.equals("customers");
        LinearLayout form = column();
        EditText name = fieldValue("الاسم", "");
        EditText phone = fieldValue("رقم الهاتف", "");
        form.addView(name); form.addView(phone);
        new AlertDialog.Builder(this).setTitle(customer ? "إضافة زبون" : "إضافة مورد").setView(form)
                .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", (d, w) -> {
                    if (name.length() == 0) { toast("الاسم مطلوب"); return; }
                    try { db.addPerson(table, text(name), text(phone)); open(customer ? "customers" : "suppliers"); }
                    catch (Exception e) { toast(errorMessage(e)); }
                }).show();
    }

    private void collectDialog(String[] person) {
        LinearLayout form = column();
        EditText amount = numberField("مبلغ التحصيل", "0");
        EditText note = fieldValue("ملاحظة", "تحصيل من " + person[1]);
        form.addView(amount); form.addView(note);
        new AlertDialog.Builder(this).setTitle("تسجيل تحصيل").setView(form)
                .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", (d, w) -> {
                    try { db.collect(Long.parseLong(person[0]), parse(amount), text(note)); open("customers"); }
                    catch (Exception e) { toast(errorMessage(e)); }
                }).show();
    }

    private void showExpenses() {
        content.addView(title("المصروفات والخزنة"));
        content.addView(label(db.dashboard()));
        EditText amount = numberField("قيمة المصروف", "");
        EditText note = fieldValue("البيان", "");
        content.addView(amount); content.addView(note);
        Button save = button("تسجيل المصروف");
        content.addView(save);
        save.setOnClickListener(v -> {
            try { db.addExpense(parse(amount), text(note)); toast("تم تسجيل المصروف"); open("expenses"); }
            catch (Exception e) { toast(errorMessage(e)); }
        });
    }

    private void supplierPaymentDialog(String[] supplier) {
        LinearLayout form = column();
        EditText amount = numberField("مبلغ السداد", "0");
        EditText note = fieldValue("ملاحظة", "سداد للمورد " + supplier[1]);
        form.addView(amount); form.addView(note);
        new AlertDialog.Builder(this).setTitle("سداد دين مورد").setView(form)
                .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", (d, w) -> {
                    try { db.paySupplier(Long.parseLong(supplier[0]), parse(amount), text(note)); open("suppliers"); }
                    catch (Exception e) { toast(errorMessage(e)); }
                }).show();
    }

    private void showReturns() {
        content.addView(title("المرتجعات"));
        List<StoreDb.SaleRecord> invoices = db.sales();
        if (invoices.isEmpty()) { content.addView(label("لا توجد فواتير بيع.")); return; }
        for (StoreDb.SaleRecord invoice : invoices) {
            Button row = button(invoice.invoiceNo + " · " + invoice.total + " ج.س · " + invoice.createdAt);
            content.addView(row);
            row.setOnClickListener(v -> {
                List<StoreDb.SaleItemRecord> items = db.saleItems(invoice.id);
                ArrayList<StoreDb.SaleItemRecord> available = new ArrayList<>();
                ArrayList<String> labels = new ArrayList<>();
                for (StoreDb.SaleItemRecord item : items) {
                    if (item.quantity > item.returned) { available.add(item); labels.add(item.display()); }
                }
                if (available.isEmpty()) { toast("لا توجد كميات قابلة للإرجاع"); return; }
                new AlertDialog.Builder(this).setTitle("اختر بنداً للمرتجع").setItems(labels.toArray(new String[0]), (dialog, index) -> {
                    StoreDb.SaleItemRecord item = available.get(index);
                    EditText quantity = numberField("كمية المرتجع (المتاح " + (item.quantity-item.returned) + ")", "1");
                    new AlertDialog.Builder(this).setTitle("إرجاع " + item.name).setView(quantity)
                            .setNegativeButton("إلغاء", null).setPositiveButton("تأكيد المرتجع", (confirm, which) -> {
                                try { db.returnSaleItem(item.id, parse(quantity)); toast("تم تسجيل المرتجع"); open("returns"); }
                                catch (Exception e) { toast(errorMessage(e)); }
                            }).show();
                }).show();
            });
        }
    }

    private void showCashbox() {
        content.addView(title("الخزنة"));
        content.addView(label(db.dashboard()));
        EditText amount = numberField("المبلغ", "");
        EditText note = fieldValue("البيان", "");
        content.addView(amount); content.addView(note);
        Button deposit = button("إيداع");
        Button withdrawal = button("سحب");
        content.addView(deposit); content.addView(withdrawal);
        deposit.setOnClickListener(v -> moveCash(true, amount, note));
        withdrawal.setOnClickListener(v -> moveCash(false, amount, note));
    }

    private void showStatement(String table, String[] person) {
        String statement = db.statement(table, Long.parseLong(person[0]));
        new AlertDialog.Builder(this).setTitle("كشف حساب " + person[1]).setMessage(statement)
                .setPositiveButton("مشاركة", (d, w) -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, statement);
                    startActivity(Intent.createChooser(share, "مشاركة كشف الحساب"));
                }).setNegativeButton("إغلاق", null).show();
    }

    private void showEmployees() {
        content.addView(title("الموظفون والحسابات"));
        String[][] accounts = {{"admin", "المدير"}, {"cashier", "الكاشير"}, {"stockkeeper", "أمين المخزن"}};
        for (String[] account : accounts) {
            Button reset = button(account[1] + " · " + account[0] + " · تغيير كلمة المرور");
            content.addView(reset);
            reset.setOnClickListener(v -> {
                EditText password = passwordField("كلمة مرور جديدة (8 أحرف على الأقل)");
                new AlertDialog.Builder(this).setTitle("تغيير كلمة مرور " + account[1]).setView(password)
                        .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", (d, w) -> {
                            if (password.length() < 8) { toast("كلمة المرور قصيرة جداً"); return; }
                            try { db.updateUserPassword(account[0], passwordHash(password.getText().toString())); toast("تم تغيير كلمة المرور"); }
                            catch (Exception e) { toast(errorMessage(e)); }
                        }).show();
            });
        }
    }

    private void showInvoices() {
        content.addView(title("فواتير البيع"));
        for (StoreDb.SaleRecord invoice : db.sales()) {
            Button row = button(invoice.invoiceNo + " · " + invoice.total + " ج.س · " + invoice.createdAt);
            content.addView(row);
            row.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(invoice.invoiceNo)
                    .setMessage(db.invoiceText(invoice.id))
                    .setPositiveButton("مشاركة واتساب", (d, w) -> shareInvoice(invoice.id))
                    .setNeutralButton("طباعة", (d, w) -> printInvoice(invoice.id))
                    .setNegativeButton("إغلاق", null).show());
        }
    }

    private void shareInvoice(long invoiceId) {
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, db.invoiceText(invoiceId));
        try {
            share.setPackage("com.whatsapp");
            startActivity(share);
        } catch (Exception notAvailable) {
            share.setPackage(null);
            startActivity(Intent.createChooser(share, "مشاركة الفاتورة"));
        }
    }

    private void printInvoice(long invoiceId) {
        WebView web = new WebView(this);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                PrintManager manager = (PrintManager) getSystemService(PRINT_SERVICE);
                if (manager != null) manager.print("فاتورة مغلق ابن عمر",
                        view.createPrintDocumentAdapter("فاتورة " + invoiceId), new android.print.PrintAttributes.Builder().build());
            }
        });
        String html = "<html dir='rtl'><meta charset='utf-8'><body style='font-family:sans-serif'>" +
                "<pre style='white-space:pre-wrap'>" + Html.escapeHtml(db.invoiceText(invoiceId)) + "</pre></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    private void showReports() {
        content.addView(title("التقارير"));
        TextView summary = label(db.reports());
        content.addView(summary);
        Button day = button("اليوم");
        Button month = button("هذا الشهر");
        Button year = button("هذه السنة");
        content.addView(day); content.addView(month); content.addView(year);
        day.setOnClickListener(v -> summary.setText(db.periodSalesReport("day") + "\n\n" + db.reports()));
        month.setOnClickListener(v -> summary.setText(db.periodSalesReport("month") + "\n\n" + db.reports()));
        year.setOnClickListener(v -> summary.setText(db.periodSalesReport("year") + "\n\n" + db.reports()));
        Button csv = button("تصدير Excel (CSV)");
        Button pdf = button("تصدير ملخص PDF");
        content.addView(csv); content.addView(pdf);
        csv.setOnClickListener(v -> createDocument(REQUEST_CSV, "text/csv", "تقرير-مغلق-ابن-عمر.csv"));
        pdf.setOnClickListener(v -> createDocument(REQUEST_PDF, "application/pdf", "تقرير-مغلق-ابن-عمر.pdf"));
    }

    private void showSettings() {
        content.addView(title("الإعدادات والنسخ الاحتياطي"));
        Button backup = button("إنشاء نسخة SQLite احتياطية");
        Button restore = button("استعادة نسخة SQLite");
        content.addView(backup); content.addView(restore);
        backup.setOnClickListener(v -> createDocument(REQUEST_BACKUP, "application/x-sqlite3", "ibn-omar-backup.db"));
        restore.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQUEST_RESTORE);
        });
        content.addView(label("Firebase غير مفعّل حتى تضاف إعدادات مشروعك وقواعد الأمان. لا تضع مفاتيح حقيقية في المصدر."));
    }

    private void createDocument(int request, String mime, String filename) {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        startActivityForResult(intent, request);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_BACKUP) exportDatabase(uri);
            else if (requestCode == REQUEST_RESTORE) restoreDatabase(uri);
            else if (requestCode == REQUEST_CSV) writeText(uri, db.reportCsv(), "text/csv");
            else if (requestCode == REQUEST_PDF) writePdf(uri);
        } catch (Exception e) {
            toast("تعذر إكمال العملية: " + errorMessage(e));
        }
    }

    private void exportDatabase(Uri destination) throws Exception {
        File database = getDatabasePath("ibn_omar_store.db");
        db.close();
        try (InputStream input = new FileInputStream(database);
             OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IllegalStateException("تعذر فتح ملف النسخة الاحتياطية");
            copy(input, output);
        } finally {
            db = new StoreDb(this);
        }
        toast("تم إنشاء النسخة الاحتياطية");
    }

    private void restoreDatabase(Uri source) throws Exception {
        File database = getDatabasePath("ibn_omar_store.db");
        File incoming = new File(database.getParentFile(), "restore-import.db");
        try (InputStream input = getContentResolver().openInputStream(source);
             OutputStream output = new FileOutputStream(incoming)) {
            if (input == null) throw new IllegalArgumentException("تعذر قراءة ملف النسخة");
            copy(input, output);
        }
        if (incoming.length() == 0 || incoming.length() > 512L * 1024 * 1024) {
            incoming.delete();
            throw new IllegalArgumentException("حجم ملف النسخة غير مقبول");
        }
        try (SQLiteDatabase candidate = SQLiteDatabase.openDatabase(incoming.getPath(), null, SQLiteDatabase.OPEN_READONLY);
             Cursor integrity = candidate.rawQuery("PRAGMA integrity_check", null)) {
            if (!integrity.moveToFirst() || !"ok".equalsIgnoreCase(integrity.getString(0)))
                throw new IllegalArgumentException("قاعدة البيانات في النسخة غير سليمة");
            try (Cursor tables = candidate.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('users','products','sales')", null)) {
                if (!tables.moveToFirst() || tables.getInt(0) != 3)
                    throw new IllegalArgumentException("الملف ليس نسخة من تطبيق مغلق ابن عمر");
            }
        }
        db.close();
        File previous = new File(database.getParentFile(), "restore-previous.db");
        try {
            copyFile(database, previous);
            deleteDatabaseJournals(database);
            if (!incoming.renameTo(database)) throw new IllegalStateException("تعذر استبدال قاعدة البيانات");
            db = new StoreDb(this);
            db.getWritableDatabase();
            previous.delete();
            toast("تمت استعادة البيانات");
        } catch (Exception e) {
            if (previous.exists()) {
                database.delete();
                previous.renameTo(database);
            }
            db = new StoreDb(this);
            throw e;
        } finally {
            incoming.delete();
        }
    }

    private void deleteDatabaseJournals(File database) {
        new File(database.getPath() + "-wal").delete();
        new File(database.getPath() + "-shm").delete();
        new File(database.getPath() + "-journal").delete();
    }

    private void copyFile(File source, File destination) throws Exception {
        try (InputStream input = new FileInputStream(source); OutputStream output = new FileOutputStream(destination)) {
            copy(input, output);
        }
    }

    private void copy(InputStream input, OutputStream output) throws Exception {
        byte[] buffer = new byte[8192];
        int read;
        long total = 0;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > 512L * 1024 * 1024) throw new IllegalArgumentException("الملف يتجاوز الحد المسموح");
            output.write(buffer, 0, read);
        }
        output.flush();
    }

    private void writeText(Uri destination, String value, String mime) throws Exception {
        try (OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IllegalStateException("تعذر كتابة الملف");
            output.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        toast(mime.equals("text/csv") ? "تم تصدير التقرير بصيغة CSV المتوافقة مع Excel" : "تم التصدير");
    }

    private void writePdf(Uri destination) throws Exception {
        PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(20);
        page.getCanvas().drawText("مغلق ابن عمر", 450, 55, paint);
        paint.setTextSize(14);
        String[] lines = db.reports().split("\n");
        for (int i = 0; i < lines.length; i++) page.getCanvas().drawText(lines[i], 555, 100 + i * 30, paint);
        pdf.finishPage(page);
        try (OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
            if (output == null) throw new IllegalStateException("تعذر كتابة ملف PDF");
            pdf.writeTo(output);
        } finally { pdf.close(); }
        toast("تم تصدير ملخص PDF");
    }

    private void moveCash(boolean deposit, EditText amount, EditText note) {
        try {
            db.recordCashMovement(deposit, parse(amount), text(note));
            toast(deposit ? "تم تسجيل الإيداع" : "تم تسجيل السحب");
            open("cashbox");
        } catch (Exception e) { toast(errorMessage(e)); }
    }

    private android.widget.Spinner spinner(List<String> values) {
        android.widget.Spinner spinner = new android.widget.Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private EditText passwordField(String hint) {
        EditText e = field(hint); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); return e;
    }

    private EditText numberField(String hint, String value) {
        EditText e = fieldValue(hint, value);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    private EditText fieldValue(String hint, String value) { EditText e = field(hint); e.setText(value); return e; }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(16);
        return e;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(12, 8, 12, 8);
        return l;
    }

    private TextView title(String text) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(24); v.setGravity(Gravity.CENTER);
        v.setPadding(8, 16, 8, 16); return v;
    }

    private TextView label(String text) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(16); v.setPadding(8, 10, 8, 10); return v;
    }

    private Button button(String text) {
        Button b = new Button(this); b.setText(text); b.setTextSize(15); return b;
    }

    private void setPage(View view) {
        setContentView(view);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    private String passwordHash(String password) {
        try {
            byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, 256);
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return "v1:" + hex(salt) + ":" + hex(hash);
        } catch (Exception e) { throw new IllegalStateException("تعذر تأمين كلمة المرور", e); }
    }

    private boolean passwordMatches(String password, String encoded) {
        if (encoded == null) return false;
        try {
            String[] parts = encoded.split(":");
            if (parts.length != 3 || !parts[0].equals("v1")) return false;
            byte[] salt = unhex(parts[1]);
            byte[] expected = unhex(parts[2]);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120000, expected.length * 8);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
            spec.clearPassword();
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) { return false; }
    }

    private String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) s.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
        return s.toString();
    }

    private byte[] unhex(String value) {
        if ((value.length() & 1) != 0) throw new IllegalArgumentException("Invalid hash");
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++) result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return result;
    }

    private String text(EditText e) { return e.getText().toString().trim(); }
    private String safe(String value) { return value == null ? "" : value; }
    private double parse(EditText e) {
        try { return Double.parseDouble(text(e)); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("أدخل رقماً صحيحاً"); }
    }
    private String roleLabel(String value) {
        if ("manager".equals(value)) return "المدير";
        if ("cashier".equals(value)) return "الكاشير";
        return "أمين المخزن";
    }
    private String errorMessage(Exception e) {
        if (e instanceof android.database.sqlite.SQLiteConstraintException) return "الكود أو رقم الفاتورة مستخدم من قبل";
        return e.getMessage() == null ? "تعذر إكمال العملية" : e.getMessage();
    }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
}
