package com.project.authorization_server.repository;

import com.project.authorization_server.entity.ServiceSecureVo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceSecureRepository extends JpaRepository<ServiceSecureVo, String> {}
