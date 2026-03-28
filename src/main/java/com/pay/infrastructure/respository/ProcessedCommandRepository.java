package com.pay.infrastructure.respository;

import com.pay.infrastructure.entity.ProcessedCommand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ProcessedCommandRepository extends JpaRepository<ProcessedCommand, UUID> {
    // Used to check if a CommandID has already been handled
}