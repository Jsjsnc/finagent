package com.finagent.platform.identity.repository;

import com.finagent.platform.identity.model.UserEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    @EntityGraph(attributePaths = {"organization", "roles", "roles.permissions"})
    Optional<UserEntity> findByUsername(String username);

    boolean existsByUsername(String username);
}

