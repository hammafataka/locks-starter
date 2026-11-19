package dev.mfataka.locks.core.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import dev.mfataka.locks.api.enums.JdbcReleaseMechanism;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 13.03.2023 11:03
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@ConfigurationProperties(prefix = "locks.starter")
public class LocksCorePropertyConfig {
    private boolean enabled = true;
    private boolean debugEnabled = true;
    private boolean distributedEnabled = true;
    private Duration maxAge = Duration.ofMinutes(5);
    private Duration cleanupInterval = Duration.ofMinutes(4);
    private JdbcReleaseMechanism releaseMechanism = JdbcReleaseMechanism.DEFAULT;
    private EndpointProperties endpoint = EndpointProperties.defaults();

    public static LocksCorePropertyConfig defaults() {
        return new LocksCorePropertyConfig(true,
                true,
                true,
                Duration.ofMinutes(5),
                Duration.ofMinutes(4),
                JdbcReleaseMechanism.DEFAULT,
                EndpointProperties.defaults()
        );
    }


    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EndpointProperties {
        private String baseUrl;
        private boolean secure;
        private String username;
        private String password;


        public User asUser() {
            return new User(username, password, List.of(new SimpleGrantedAuthority(username)));
        }

        public static EndpointProperties defaults() {
            return new EndpointProperties(
                    "/locks",
                    true,
                    "lock",
                    "$2a$12$PuLr16VIffaa/IKTHD0jAOeegZJVKYuWCAiTU8evXjvs38HEx3ml."
            );
        }
    }
}
