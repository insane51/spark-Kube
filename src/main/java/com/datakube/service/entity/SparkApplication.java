package com.datakube.service.entity;

import com.datakube.service.enums.Status;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "spark_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SparkApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id; // Unique job ID

    @Column(nullable = false)
    private String appName;

    @Column(nullable = false)
    private String podIp;

    @Column(nullable = false)
    private String namespace;

    @Column(nullable = false)
    private String image;

    @Column(nullable = false)
    private String mainClass;

    @Column(nullable = false)
    private String mainJarPath;

    /**
     * Store arguments as a JSON stringified array, e.g. ["--input", "/data", "--output", "/out"]
     */
    @Lob
    private String arguments;

    @Column(nullable = false)
    private int driverCores = 1;

    @Column(nullable = false)
    private String driverMemory = "512m";

    @Column(nullable = false)
    private int executorCores = 1;

    @Column(nullable = false)
    private String executorMemory = "512m";

    @Column(nullable = false)
    private int executorInstances = 2;

    /**
     * Store sparkConf as JSON (serialized key-value pairs)
     */
    @Lob
    private String sparkConf;

    /**
     * Log path for Spark event/logs directory
     */
    private String logsPath;

    /**
     * Status: SUBMITTED, RUNNING, COMPLETED, FAILED, KILLED
     */
    @Column(nullable = false)
    private Status status = Status.SUBMITTED;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}