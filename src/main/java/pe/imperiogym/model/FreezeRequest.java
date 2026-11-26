package pe.imperiogym.model;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "freeze_requests")
public class FreezeRequest {

    @Id
    public UUID id = UUID.randomUUID();

    @ManyToOne(optional = false)
    @JoinColumn(name = "member_id")
    public Member member;

    @ManyToOne(optional = false)
    @JoinColumn(name = "membership_id")
    public Membership membership;

    public String kind;

    @Column(name = "starts_on")
    public LocalDate startsOn;

    @Column(name = "ends_on")
    public LocalDate endsOn;

    @Column(length = 1000)
    public String reason;

    public String status = "ENVIADA";
    public String rejection;

    @Column(name = "created_at")
    public Instant createdAt;

    @Column(name = "file_path")
    public String filePath;

    @Column(name = "file_name")
    public String fileName;

    @Column(name = "file_type")
    public String fileType;

    @Column(name = "file_size")
    public Long fileSize;

    public String getStatusLabel() {
        return switch (status) {
            case "EN_REVISION" -> "En revisión";
            case "APROBADA" -> "Aprobada";
            case "RECHAZADA" -> "Rechazada";
            default -> "Enviada";
        };
    }
}
