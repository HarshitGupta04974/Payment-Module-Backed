package com.pay.infrastructure.respository;

import com.pay.infrastructure.entity.AccountView;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AccountViewRepository extends JpaRepository<AccountView, UUID> {
    // Standard CRUD for the balance lookup table
}
