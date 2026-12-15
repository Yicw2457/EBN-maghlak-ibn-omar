package sd.ibnomar.maghlak;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class LedgerMath {
    private LedgerMath() {}

    static double stockQuantity(double enteredQuantity, double unitsPerEnteredUnit) {
        if (!finite(enteredQuantity) || !finite(unitsPerEnteredUnit)
                || enteredQuantity <= 0 || unitsPerEnteredUnit <= 0)
            throw new IllegalArgumentException("الكمية ومعامل الوحدة يجب أن يكونا أكبر من صفر");
        return BigDecimal.valueOf(enteredQuantity)
                .multiply(BigDecimal.valueOf(unitsPerEnteredUnit))
                .setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    static double invoiceTotal(double quantity, double unitPrice, double discount) {
        if (!finite(quantity) || !finite(unitPrice) || !finite(discount)
                || quantity <= 0 || unitPrice < 0 || discount < 0)
            throw new IllegalArgumentException("بيانات الفاتورة غير صحيحة");
        BigDecimal subtotal = BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(unitPrice));
        BigDecimal total = subtotal.subtract(BigDecimal.valueOf(discount));
        if (total.signum() < 0) throw new IllegalArgumentException("الخصم أكبر من قيمة الفاتورة");
        return total.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    static double outstanding(double total, double paid) {
        if (!finite(total) || !finite(paid) || total < 0 || paid < 0 || paid > total)
            throw new IllegalArgumentException("المبلغ المدفوع غير صحيح");
        return BigDecimal.valueOf(total).subtract(BigDecimal.valueOf(paid))
                .setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static boolean finite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
