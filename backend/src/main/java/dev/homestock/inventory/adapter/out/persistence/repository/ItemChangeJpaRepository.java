package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemChangeJpaRepository extends JpaRepository<ItemChangeEntity, UUID> {
  Optional<ItemChangeEntity> findByHouseholdIdAndIdempotencyKey(
      UUID householdId, UUID idempotencyKey);
}
