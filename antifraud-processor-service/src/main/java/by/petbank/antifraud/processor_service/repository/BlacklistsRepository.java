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
        return new HashSet<>(jdbcTemplate.query(sql,
                (rs, rowNum) -> rs.getString("ip_address")));
    }

    public Set<String> getAllBlacklistedApps(){
        String sql = "SELECT app_name FROM blacklisted_apps";
        return new HashSet<>(jdbcTemplate.query(sql,
                (rs, rowNum) -> rs.getString("app_name")));
    }

    public Set<String> getAllBlacklistedFps(){
        String sql = "SELECT fingerprint FROM blacklisted_fps";
        return new HashSet<>(jdbcTemplate.query(sql,
                (rs, rowNum) -> rs.getString("fingerprint")));
    }
}
