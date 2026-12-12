package com.project.authorization_server.repository;

import com.project.authorization_server.entity.MemberVo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<MemberVo, String> {
    MemberVo findUserByUserId(String userId);
}
