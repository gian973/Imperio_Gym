package pe.imperiogym.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import pe.imperiogym.model.PaymentOrder;

public final class ReceiptSupport {

    private static final BigDecimal IGV_DIVISOR = new BigDecimal("1.18");
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern(
        "dd/MM/yyyy HH:mm:ss"
    );
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record QrCell(int x, int y) {}

    public record Receipt(
        String ruc,
        String businessName,
        String address,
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
        BigDecimal unitValue,
        BigDecimal unitPrice,
        BigDecimal subtotal,
        BigDecimal igv,
        BigDecimal total,
        String amountInWords,
        String digestHash,
        List<QrCell> qrCells
    ) {}

    private ReceiptSupport() {}

    public static String seriesNumber(UUID orderId) {
        long n = Math.floorMod(
            orderId.getMostSignificantBits() ^ orderId.getLeastSignificantBits(),
            100_000_000L
        );
        return String.format(Locale.ROOT, "B001-%08d", n);
    }

    public static Receipt from(PaymentOrder order) {
        BigDecimal total = order.amount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotal = total.divide(IGV_DIVISOR, 2, RoundingMode.HALF_UP);
        BigDecimal igv = total.subtract(subtotal).setScale(2, RoundingMode.HALF_UP);
        String series = seriesNumber(order.id);
        String issuedAt = order.paidAt != null
            ? DATE_TIME.format(order.paidAt.atZone(LIMA))
            : DATE_TIME.format(order.createdAt.atZone(LIMA));
        String kindLabel = "COMPRA".equals(order.kind)
            ? "Compra de membresía"
            : "Renovación de membresía";
        String period = (order.membershipStart != null && order.membershipEnd != null)
            ? " · Vigencia del " +
              DATE.format(order.membershipStart) +
              " al " +
              DATE.format(order.membershipEnd)
            : "";
        String description =
            order.plan.name +
            " (" +
            kindLabel +
            " · " +
            order.months +
            (order.months == 1 ? " mes" : " meses") +
            period +
            ")";
        String operationCode = order.providerId != null ? order.providerId : order.id.toString();
        byte[] digest = sha256(
            series + "|20601234567|" + order.id + "|" + operationCode + "|" + total + "|" + issuedAt
        );
        String digestHash = Base64.getEncoder().encodeToString(digest).substring(0, 28);
        return new Receipt(
            "20601234567",
            "IMPERIO GYM S.A.C.",
            "Av. La Marina 2150, San Miguel, Lima - Perú",
            "BOLETA DE VENTA ELECTRÓNICA",
            series,
            issuedAt,
            order.member.name,
            order.member.email,
            "SOLES (PEN)",
            "Contado · Mercado Pago",
            operationCode,
            order.plan.id.toUpperCase(Locale.ROOT),
            description,
            subtotal,
            total,
            subtotal,
            igv,
            total,
            amountInWords(total),
            digestHash,
            qrMatrix(digest)
        );
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(
                value.getBytes(StandardCharsets.UTF_8)
            );
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<QrCell> qrMatrix(byte[] seed) {
        int size = 21;
        boolean[][] grid = new boolean[size][size];
        boolean[][] reserved = new boolean[size][size];
        drawFinder(grid, reserved, 0, 0);
        drawFinder(grid, reserved, size - 7, 0);
        drawFinder(grid, reserved, 0, size - 7);
        for (int i = 8; i < size - 8; i++) {
            reserved[6][i] = true;
            reserved[i][6] = true;
            grid[6][i] = (i % 2 == 0);
            grid[i][6] = (i % 2 == 0);
        }
        int bit = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!reserved[y][x]) {
                    byte b = seed[(bit / 8) % seed.length];
                    grid[y][x] = ((b >> (bit % 8)) & 1) == 1;
                    bit++;
                }
            }
        }
        List<QrCell> cells = new ArrayList<>();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (grid[y][x]) cells.add(new QrCell(x, y));
            }
        }
        return cells;
    }

    private static void drawFinder(boolean[][] grid, boolean[][] reserved, int ox, int oy) {
        for (int dy = -1; dy <= 7; dy++) {
            for (int dx = -1; dx <= 7; dx++) {
                int x = ox + dx;
                int y = oy + dy;
                if (x < 0 || y < 0 || x >= grid.length || y >= grid.length) continue;
                reserved[y][x] = true;
                if (dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6) {
                    boolean border = dx == 0 || dx == 6 || dy == 0 || dy == 6;
                    boolean center = dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4;
                    grid[y][x] = border || center;
                }
            }
        }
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
