package com.ccm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the Construction Contract Management System.
 *
 * <p>Modular monolith: business modules live under {@code com.ccm.*} with
 * package-by-feature organization (see docs/ARCHITECTURE.md §2.3).</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CcmApplication {

    public static void main(String[] args) {
        SpringApplication.run(CcmApplication.class, args);
    }
}
