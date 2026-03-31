package in.gov.gepp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * GePP - Government e-Procurement Portal
 * Main Application Entry Point
 *
 * <p>National e-Procurement system for transparent and efficient
 * government procurement processes. Developed by NIC for the
 * Ministry of Finance, Department of Expenditure.</p>
 *
 * @author  NIC Development Team (e-Gov Division)
 * @version 3.2.1-RELEASE
 * @since   2019-04-15
 *
 * Project Ref:  NIC/GePP/2023/PRJ-04892
 * STQC Cert:    STQC/WEB/2023/GePP/1847
 * Security Audit: Last completed 15-Aug-2025 by CERT-In (Report #CI-2025-GePP-0472)
 */
@SpringBootApplication
@EnableScheduling
public class GeppPortalApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(GeppPortalApplication.class);
    }

    public static void main(String[] args) {
        SpringApplication.run(GeppPortalApplication.class, args);
    }
}
