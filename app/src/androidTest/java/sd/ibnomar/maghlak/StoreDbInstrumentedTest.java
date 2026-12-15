package sd.ibnomar.maghlak;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class StoreDbInstrumentedTest {
    @Test public void purchaseSaleCollectionAndReturnKeepLedgerAndStockConsistent() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        context.deleteDatabase("ibn_omar_store.db");
        StoreDb db = new StoreDb(context);
        try {
            long productId = db.addProduct("سلك اختبار", "كهرباء", "اختبار", "T-1",
                    "متر", "لفة", 100, 100, 1, 2, 1, 5);
            long supplierId = db.addPerson("suppliers", "مورد اختبار", "");
            db.buy(Collections.singletonList(new StoreDb.InvoiceLine(productId, 2, 100, "لفة")),
                    200, supplierId, "P-TEST");
            assertEquals(300, db.products("").get(0).stock, 0.0001);

            long customerId = db.addPerson("customers", "زبون اختبار", "");
            db.sell(Collections.singletonList(new StoreDb.InvoiceLine(productId, 2.5, 2, "متر")),
                    1, 2, customerId, "S-TEST");
            assertEquals(297.5, db.products("").get(0).stock, 0.0001);
            assertEquals(2, Double.parseDouble(db.people("customers").get(0)[3]), 0.0001);

            db.collect(customerId, 1, "اختبار تحصيل");
            assertEquals(1, Double.parseDouble(db.people("customers").get(0)[3]), 0.0001);
            StoreDb.SaleRecord invoice = db.sales().get(0);
            db.returnSaleItem(db.saleItems(invoice.id).get(0).id, 0.5);
            assertEquals(298, db.products("").get(0).stock, 0.0001);
            assertEquals(0.2, Double.parseDouble(db.people("customers").get(0)[3]), 0.0001);
            assertTrue(db.movementHistory(productId).contains("مرتجع بيع"));
        } finally {
            db.close();
            context.deleteDatabase("ibn_omar_store.db");
        }
    }
}
