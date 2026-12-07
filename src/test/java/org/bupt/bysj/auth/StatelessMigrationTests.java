package org.bupt.bysj.auth;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import com.zaxxer.hikari.HikariDataSource;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class StatelessMigrationTests {
    @Test void upgradeRemovesTokenTablesButPreservesUsers() throws Exception {
        String url = "jdbc:h2:mem:upgrade_" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        // Use a pool, as production does: H2 2.4 CHECK expressions retain the migration connection's comparison context.
        try (var source = new HikariDataSource()) {
            source.setJdbcUrl(url);
            source.setUsername("sa");
            source.setPassword("");
            source.setMaximumPoolSize(2);
            Flyway.configure().dataSource(source).target("1").load().migrate();
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            sql.execute("insert into sys_user(username,password_hash,real_name,role,enabled,created_at,updated_at) values('existing','unchanged-hash','Existing','STUDENT',true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
            sql.execute("insert into auth_session(id,user_id,expires_at,created_at) select '00000000-0000-0000-0000-000000000001',id,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP from sys_user");
            sql.execute("insert into auth_refresh_token(session_id,token_hash,expires_at,created_at) values('00000000-0000-0000-0000-000000000001','old-refresh',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)");
        }
        Flyway.configure().dataSource(source).load().migrate();
        try (var connection = source.getConnection(); var sql = connection.createStatement()) {
            try (var rows = sql.executeQuery("select username,password_hash from sys_user")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("existing");
                assertThat(rows.getString(2)).isEqualTo("unchanged-hash");
            }
            try (var tables = sql.executeQuery("select count(*) from information_schema.tables where lower(table_name) in ('auth_session','auth_refresh_token')")) {
                tables.next(); assertThat(tables.getInt(1)).isZero();
            }
        }
        }
    }
}
