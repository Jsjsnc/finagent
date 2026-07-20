package com.finagent.platform.identity.bootstrap;

import com.finagent.platform.config.FinAgentProperties;
import com.finagent.platform.identity.model.OrganizationEntity;
import com.finagent.platform.identity.model.RoleEntity;
import com.finagent.platform.identity.model.UserEntity;
import com.finagent.platform.identity.repository.OrganizationRepository;
import com.finagent.platform.identity.repository.RoleRepository;
import com.finagent.platform.identity.repository.UserRepository;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    private static final String DEMO_ORGANIZATION_CODE = "FINAGENT_DEMO";
    private static final String ADMIN_ROLE_CODE = "ADMIN";

    private final FinAgentProperties properties;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public BootstrapAdminInitializer(
            FinAgentProperties properties,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        FinAgentProperties.Bootstrap bootstrap = properties.bootstrap();

        if (!bootstrap.enabled()) {
            return;
        }

        if (bootstrap.password() == null || bootstrap.password().isBlank()) {
            throw new IllegalStateException(
                    "启用初始管理员时必须配置 BOOTSTRAP_ADMIN_PASSWORD");
        }

        String username = bootstrap.username().trim();
        if (userRepository.existsByUsername(username)) {
            log.info("初始管理员已存在，跳过创建：{}", username);
            return;
        }

        OrganizationEntity organization = organizationRepository
                .findByCode(DEMO_ORGANIZATION_CODE)
                .orElseThrow(() -> new IllegalStateException(
                        "找不到演示组织：" + DEMO_ORGANIZATION_CODE));

        RoleEntity adminRole = roleRepository
                .findByCode(ADMIN_ROLE_CODE)
                .orElseThrow(() -> new IllegalStateException(
                        "找不到管理员角色：" + ADMIN_ROLE_CODE));

        UserEntity admin = UserEntity.create(
                organization,
                username,
                passwordEncoder.encode(bootstrap.password()),
                bootstrap.displayName(),
                Set.of(adminRole));

        userRepository.save(admin);
        log.info("初始管理员创建成功：{}", username);
    }
}
