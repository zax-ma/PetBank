package by.petbank.antifraud.processor_service.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class BlacklistsRepository {
    private final JdbcTemplate jdbcTemplate;

    public Set<String> getAllBlacklistedIps(){
        String sql = "SELECT ip_address FROM blacklisted_ips";
        return new HashSet<>(jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("ip_address")));
    }
}
