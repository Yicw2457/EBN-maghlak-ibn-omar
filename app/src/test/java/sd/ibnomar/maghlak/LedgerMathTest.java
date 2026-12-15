package sd.ibnomar.maghlak;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class LedgerMathTest {
    @Test public void convertsWholeCableCoilToBaseMeters() {
        assertEquals(100.0, LedgerMath.stockQuantity(1, 100), 0.00001);
    }

    @Test public void convertsFractionalPipeLength() {
        assertEquals(2.75, LedgerMath.stockQuantity(2.75, 1), 0.00001);
    }

    @Test public void invoiceTotalsAndOutstandingUseCurrencyPrecision() {
        assertEquals(29.50, LedgerMath.invoiceTotal(3, 10.25, 1.25), 0.00001);
        assertEquals(9.50, LedgerMath.outstanding(29.50, 20), 0.00001);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNegativeInventoryConversion() {
        LedgerMath.stockQuantity(-1, 100);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDiscountAboveInvoiceSubtotal() {
        LedgerMath.invoiceTotal(1, 10, 11);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInfiniteUnitConversion() {
        LedgerMath.stockQuantity(1, Double.POSITIVE_INFINITY);
    }
}
