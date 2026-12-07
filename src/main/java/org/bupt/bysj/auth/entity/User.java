package org.bupt.bysj.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "sys_user")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String username;
    @Column(nullable = false, length = 100)
    private String passwordHash;
    @Column(nullable = false, length = 100)
    private String realName;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    private Role role;
    @Column(nullable = false)
    private boolean enabled = true;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected User() {}
    public User(String username, String passwordHash, String realName, Role role, Instant now) {
        this.username = username; this.passwordHash = passwordHash; this.realName = realName;
        this.role = role; this.createdAt = now; this.updatedAt = now;
    }
    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public String getRealName() { return realName; }
    public Role getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public void changePassword(String hash, Instant now) { passwordHash = hash; updatedAt = now; }
}
