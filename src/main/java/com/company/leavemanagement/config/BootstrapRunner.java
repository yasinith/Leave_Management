package com.company.leavemanagement.config;

import com.company.leavemanagement.entity.Employee;
import com.company.leavemanagement.entity.Role;
import com.company.leavemanagement.repository.EmployeeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Creates the very first General Manager so someone can log in and create everyone else.
 * Runs only when the employee table is empty and BOOTSTRAP_GM_EMAIL / BOOTSTRAP_GM_PASSWORD are set.
 */
@Component
public class BootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapRunner.class);

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final String name;
    private final String email;
    private final String password;
    private final String joinDate;

    public BootstrapRunner(EmployeeRepository employeeRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.bootstrap.gm-name}") String name,
                           @Value("${app.bootstrap.gm-email}") String email,
                           @Value("${app.bootstrap.gm-password}") String password,
                           @Value("${app.bootstrap.gm-join-date:}") String joinDate) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.name = name;
        this.email = email;
        this.password = password;
        this.joinDate = joinDate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (employeeRepository.count() > 0 || email.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 8) {
            log.warn("BOOTSTRAP_GM_PASSWORD must be at least 8 characters; General Manager not created.");
            return;
        }
        Employee gm = new Employee();
        gm.setName(name);
        gm.setEmail(email.trim().toLowerCase(Locale.ROOT));
        gm.setPasswordHash(passwordEncoder.encode(password));
        gm.setRole(Role.GM);
        gm.setJoinDate(joinDate.isBlank() ? LocalDate.now() : LocalDate.parse(joinDate.trim()));
        gm.setActive(true);
        employeeRepository.save(gm);
        log.info("Created the first General Manager account for {}", gm.getEmail());
    }
}
