package com.finagent.platform.identity.repository;

import com.finagent.platform.identity.model.RoleEntity;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<RoleEntity, Long> {

    Optional<RoleEntity> findByCode(String code);

    @EntityGraph(attributePaths = {"permissions"})
    List<RoleEntity> findAllByOrderById();

    @EntityGraph(attributePaths = {"permissions"})
    List<RoleEntity> findAllByCodeIn(Collection<String> codes);
}
