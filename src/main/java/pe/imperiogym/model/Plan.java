package pe.imperiogym.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "plans")
public class Plan {

    @Id
    public String id;

    public String name;
    public int months;

    @Column(precision = 10, scale = 2)
    public BigDecimal price;

    @Column(name = "list_price", precision = 10, scale = 2)
    public BigDecimal listPrice;

    public String getDuration() {
        return months == 1 ? "1 mes" : months + " meses";
    }

    public BigDecimal getDiscount() {
        return listPrice.subtract(price);
    }
}
