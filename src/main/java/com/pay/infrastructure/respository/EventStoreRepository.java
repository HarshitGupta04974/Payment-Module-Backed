package com.pay.infrastructure.respository;

import com.pay.infrastructure.entity.EventModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface EventStoreRepository extends JpaRepository<EventModel, Long> {

    // CRITICAL: We MUST order by version to replay history correctly!
    List<EventModel> findByAggregateIdOrderByVersionAsc(UUID aggregateId);
}
