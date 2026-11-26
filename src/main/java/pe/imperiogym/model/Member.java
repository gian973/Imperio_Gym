package pe.imperiogym.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "members")
public class Member {

    @Id
    public UUID id = UUID.randomUUID();

    @Column(nullable = false, unique = true)
    public String email;

    @Column(nullable = false)
    public String name;

    @Column(name = "password_hash", nullable = false)
    public String passwordHash;

    @Column(nullable = false)
    public String role = "MEMBER";

    public boolean enabled = true;
    public boolean deleted;
    public String specialty = "";

    public boolean whatsapp;
    public String phone = "";
    public boolean notice7 = true;
    public boolean notice1 = true;

    protected Member() {}

    public Member(String name, String email, String hash) {
        this.name = name;
        this.email = email;
        this.passwordHash = hash;
    }
}
