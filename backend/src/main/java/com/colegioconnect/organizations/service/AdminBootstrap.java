package com.colegioconnect.organizations.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.colegioconnect.roles.AdminBootstrapService;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AdminBootstrapService bootstrap;
    private final String adminEmail;

    public AdminBootstrap(AdminBootstrapService bootstrap,
                          @Value("${app.bootstrap.admin-email:}") String adminEmail) {
        this.bootstrap = bootstrap;
        this.adminEmail = adminEmail;
    }

    @Override
    public void run(ApplicationArguments args) {
        bootstrap.bootstrap(adminEmail);
    }
}
