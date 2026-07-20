package com.finagent.platform.review.repository;

import com.finagent.platform.review.model.HumanReviewEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HumanReviewRepository extends JpaRepository<HumanReviewEntity, Long> {

    @EntityGraph(attributePaths = {"task", "task.organization", "reviewer"})
    Optional<HumanReviewEntity> findByTaskId(Long taskId);
}
