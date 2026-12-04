package pe.imperiogym.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import pe.imperiogym.model.PaymentOrder;

public final class ReceiptSupport {

    private static final BigDecimal IGV_DIVISOR = new BigDecimal("1.18");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Receipt(
        String businessName,
        String documentTitle,
        String seriesNumber,
        String issuedAt,
        String customerName,
        String customerEmail,
        String currencyLabel,
        String paymentMethod,
        String operationCode,
        String itemCode,
        String itemDescription,
        BigDecimal subtotal,
        BigDecimal igv,
        BigDecimal total,
        String amountInWords
    ) {}

    private ReceiptSupport() {}

    public static String seriesNumber(UUID orderId) {
        return "IG-" + orderId.toString().replace("-", "").toUpperCase(Locale.ROOT);
    }

    public static Receipt from(PaymentOrder order) {
        if (!"PAGADA".equals(order.status) || order.paidAt == null) {
            throw new IllegalArgumentException("La boleta requiere un pago aprobado.");
        }
        BigDecimal total = order.amount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotal = total.divide(IGV_DIVISOR, 2, RoundingMode.HALF_UP);
        BigDecimal igv = total.subtract(subtotal).setScale(2, RoundingMode.HALF_UP);
        String description = order.plan.name + " · " + order.months +
            (order.months == 1 ? " mes" : " meses") +
            ("COMPRA".equals(order.kind) ? " · Compra de membresía" : " · Renovación");
        if (order.membershipStart != null && order.membershipEnd != null) {
            description += " · Vigencia del " + DATE.format(order.membershipStart) +
                " al " + DATE.format(order.membershipEnd);
        }
        return new Receipt(
            "IMPERIO GYM", "BOLETA DE COMPRA", seriesNumber(order.id),
            DATE_TIME.format(order.paidAt.atZone(LIMA)), order.member.name, order.member.email,
            "Soles (PEN)", "Mercado Pago", order.providerId != null ? order.providerId : order.id.toString(),
            order.plan.id.toUpperCase(Locale.ROOT), description, subtotal, igv, total, amountInWords(total)
        );
    }

    static String amountInWords(BigDecimal amount) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        int soles = scaled.intValue();
        int cents = scaled.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        String words = soles == 0 ? "CERO" : intToSpanish(soles);
        return String.format(Locale.ROOT, "SON: %s CON %02d/100 SOLES", words, cents);
    }

    private static String intToSpanish(int n) {
        if (n >= 1000) {
            int thousands = n / 1000;
            int rest = n % 1000;
            String prefix = thousands == 1 ? "MIL" : intToSpanish(thousands) + " MIL";
            return rest == 0 ? prefix : prefix + " " + intToSpanish(rest);
        }
        if (n >= 100) {
            if (n == 100) return "CIEN";
            String[] hundreds = {
                "",
                "CIENTO",
                "DOSCIENTOS",
                "TRESCIENTOS",
                "CUATROCIENTOS",
                "QUINIENTOS",
                "SEISCIENTOS",
                "SETECIENTOS",
                "OCHOCIENTOS",
                "NOVECIENTOS",
            };
            int h = n / 100;
            int rest = n % 100;
            return rest == 0 ? hundreds[h] : hundreds[h] + " " + intToSpanish(rest);
        }
        if (n >= 30) {
            String[] tens = {
                "",
                "",
                "",
                "TREINTA",
                "CUARENTA",
                "CINCUENTA",
                "SESENTA",
                "SETENTA",
                "OCHENTA",
                "NOVENTA",
            };
            int t = n / 10;
            int u = n % 10;
            return u == 0 ? tens[t] : tens[t] + " Y " + intToSpanish(u);
        }
        String[] units = {
            "CERO",
            "UNO",
            "DOS",
            "TRES",
            "CUATRO",
            "CINCO",
            "SEIS",
            "SIETE",
            "OCHO",
            "NUEVE",
            "DIEZ",
            "ONCE",
            "DOCE",
            "TRECE",
            "CATORCE",
            "QUINCE",
            "DIECISEIS",
            "DIECISIETE",
            "DIECIOCHO",
            "DIECINUEVE",
            "VEINTE",
            "VEINTIUNO",
            "VEINTIDOS",
            "VEINTITRES",
            "VEINTICUATRO",
            "VEINTICINCO",
            "VEINTISEIS",
            "VEINTISIETE",
            "VEINTIOCHO",
            "VEINTINUEVE",
        };
        return units[n];
    }
}
