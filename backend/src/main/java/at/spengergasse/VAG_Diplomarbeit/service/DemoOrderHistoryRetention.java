package at.spengergasse.VAG_Diplomarbeit.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "vag.demo-pruning", havingValue = "true")
public class DemoOrderHistoryRetention {
    private static final Logger log = LoggerFactory.getLogger(DemoOrderHistoryRetention.class);
    private final DemoPresentation demo;
    private final JdbcTemplate database;

    public DemoOrderHistoryRetention(DemoPresentation demo, JdbcTemplate database) {
        this.demo = demo;
        this.database = database;
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 30000)
    public void prune() {
        if (!demo.enabled()) return;
        Integer removed = database.queryForObject("SELECT prune_demo_order_history(20)", Integer.class);
        if (removed != null && removed > 0) log.info("Demo: {} alte abgeschlossene Bestellungen entfernt.", removed);
    }
}
