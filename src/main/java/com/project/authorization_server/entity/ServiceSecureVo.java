package com.project.authorization_server.entity;

import jakarta.persistence.*;
import lombok.*;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "service_secure")
public class ServiceSecureVo {
    @Id
    @Column(name = "service_id")
    private String serviceId;
    @Column(name = "private_key", columnDefinition = "TEXT")
    private String privateKey;
    @Column(name = "public_key", columnDefinition = "TEXT")
    private String publicKey;

    @Builder
    public ServiceSecureVo(String serviceId, String privateKey, String publicKey) {
        this.serviceId = serviceId;
        this.privateKey = privateKey;
        this.publicKey = publicKey;
    }
}
