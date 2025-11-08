package com.datakube.service.repository;

import com.datakube.service.entity.SparkApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface SparkApplicationRepository extends JpaRepository<SparkApplication, UUID> {
}
