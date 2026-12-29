package com.yrootlab.onmaru.persistence.stamp;

import com.yrootlab.onmaru.persistence.jdbc.JdbcTransactionRunner;
import com.yrootlab.onmaru.stamp.CheckInPlaceLookup;
import com.yrootlab.onmaru.stamp.VerifiedPlace;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public final class JdbcCheckInPlaceLookup implements CheckInPlaceLookup {

    private final JdbcTransactionRunner transactions;

    public JdbcCheckInPlaceLookup(DataSource dataSource) {
        this(dataSource, new JdbcTransactionRunner(dataSource));
    }

    public JdbcCheckInPlaceLookup(DataSource dataSource, JdbcTransactionRunner transactions) {
        Objects.requireNonNull(dataSource, "dataSource");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public Optional<VerifiedPlace> verify(String placeId, double latitude, double longitude) {
        if (placeId == null || placeId.isBlank()) {
            return Optional.empty();
        }
        return transactions.execute(connection -> {
            try (var statement = connection.prepareStatement("""
                    SELECT mapping.place_id,
                           mapping.public_id,
                           candidate.code AS region_code,
                           ceil(ST_Distance(
                               candidate.location,
                               ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography
                           ))::integer AS distance_meters
                    FROM onmaru.catalog_place_public_ids mapping
                    JOIN %s
                    WHERE mapping.public_id = ?
                    """.formatted(StampPlaceSql.CANDIDATE))) {
                statement.setDouble(1, longitude);
                statement.setDouble(2, latitude);
                statement.setString(3, placeId);
                try (var result = statement.executeQuery()) {
                    if (!result.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(new VerifiedPlace(
                            result.getObject("place_id", java.util.UUID.class),
                            result.getString("public_id"),
                            result.getString("region_code"),
                            result.getInt("distance_meters")));
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Stamp Catalog place lookup failed", exception);
            }
        });
    }
}
