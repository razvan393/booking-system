package com.booking.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies V2 backfills staff_id on bookings that existed under V1.
 *
 * <p>Uses its own scratch database inside the ITs Postgres container (started by docker-maven-plugin,
 * see its.db.* in pom.xml), so stepping through migrations doesn't touch the database other ITs use.
 */
class V2MigrationIT {

    private static final String SERVER_URL = "jdbc:postgresql://localhost:35432/";
    private static final String ADMIN_DB = "booking_its";
    private static final String SCRATCH_DB = "v2_migration_it";
    private static final String USER = "booking";
    private static final String PASSWORD = "booking";

    @BeforeEach
    void createScratchDatabase() throws SQLException {
        try (Connection c = connect(ADMIN_DB); Statement st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + SCRATCH_DB + " WITH (FORCE)");
            st.execute("CREATE DATABASE " + SCRATCH_DB);
        }
    }

    @Test
    void backfillsStaffFromProviderOwner() throws SQLException {
        migrateTo("1");

        try (Connection c = connect(SCRATCH_DB); Statement st = c.createStatement()) {
            st.execute("""
                    INSERT INTO users (email, password_hash, first_name, last_name, role)
                    VALUES ('owner@example.com', 'h', 'Ana', 'Pop', 'PROVIDER'),
                           ('customer@example.com', 'h', 'Ion', 'Ionescu', 'CUSTOMER');
                    INSERT INTO providers (user_id, business_name)
                    SELECT id, 'Salon' FROM users WHERE email = 'owner@example.com';
                    INSERT INTO services (provider_id, name, duration_minutes, price)
                    SELECT id, 'Haircut', 60, 80 FROM providers;
                    INSERT INTO bookings (customer_id, provider_id, service_id, service_name,
                                          service_duration_minutes, total_price, currency, starts_at, ends_at)
                    SELECT u.id, s.provider_id, s.id, s.name, 60, 80, 'RON',
                           '2027-01-04T08:00:00Z', '2027-01-04T09:00:00Z'
                    FROM services s, users u WHERE u.email = 'customer@example.com';
                    """);
        }

        migrateTo("latest");

        try (Connection c = connect(SCRATCH_DB); Statement st = c.createStatement()) {
            ResultSet rs = st.executeQuery("""
                    SELECT ps.staff_role, u.email
                    FROM bookings b
                    JOIN provider_staff ps ON ps.id = b.staff_id
                    JOIN users u ON u.id = ps.user_id
                    """);
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("staff_role")).isEqualTo("OWNER");
            assertThat(rs.getString("email")).isEqualTo("owner@example.com");
            assertThat(rs.next()).isFalse();

            assertThatThrownBy(() -> st.execute("UPDATE bookings SET staff_id = NULL"))
                    .hasMessageContaining("null value");
        }
    }

    private static void migrateTo(String target) {
        Flyway.configure()
                .dataSource(SERVER_URL + SCRATCH_DB, USER, PASSWORD)
                .connectRetries(10)
                .target(target)
                .load()
                .migrate();
    }

    private static Connection connect(String database) throws SQLException {
        return DriverManager.getConnection(SERVER_URL + database, USER, PASSWORD);
    }
}
