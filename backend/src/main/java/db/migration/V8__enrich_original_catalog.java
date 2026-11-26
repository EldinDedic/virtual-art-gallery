package db.migration;

import at.spengergasse.VAG_Diplomarbeit.catalog.OriginalCatalogV8;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

public class V8__enrich_original_catalog extends BaseJavaMigration {
    @Override
    public Integer getChecksum() {
        return OriginalCatalogV8.checksum();
    }

    @Override
    public void migrate(Context context) {
        var database = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        OriginalCatalogV8.enrich(database);
    }
}
