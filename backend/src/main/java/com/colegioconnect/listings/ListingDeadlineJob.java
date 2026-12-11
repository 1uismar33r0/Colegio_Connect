package com.colegioconnect.listings;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ListingDeadlineJob {
    private final ListingLifecycleService lifecycle;

    ListingDeadlineJob(ListingLifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Scheduled(cron = "${app.listings.close-cron:0 * * * * *}", zone = "UTC")
    void closeExpiredListings() {
        lifecycle.closeExpired();
    }
}
