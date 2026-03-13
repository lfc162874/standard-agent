package com.easyai.standardagent.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 启动时初始化默认管理员账号。
 */
@Component
@RequiredArgsConstructor
public class AuthBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthBootstrapRunner.class);

    private final SysUserRepository sysUserRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.auth.bootstrap-admin-enabled:true}")
    private boolean bootstrapAdminEnabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!bootstrapAdminEnabled) {
            return;
        }
        try {
            Long count = sysUserRepository.selectCount(new LambdaQueryWrapper<>());
            if (count != null && count > 0) {
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            SysUser admin = new SysUser();
            admin.setUsername("admin");
            admin.setPassword(passwordEncoder.encode("Admin@123456"));
            admin.setNickname("系统管理员");
            admin.setRoleCode("ADMIN");
            admin.setStatus(1);
            admin.setCreatedAt(now);
            admin.setUpdatedAt(now);
            admin.setLastLoginAt(null);
            sysUserRepository.insert(admin);
            log.info("Initialized default admin account: username=admin");
        } catch (Exception ex) {
            log.warn("Skip default admin initialization. Please ensure table t_user exists.", ex);
        }
    }
}
