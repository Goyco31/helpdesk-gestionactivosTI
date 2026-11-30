package helpdesk.backend.auditoria;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Registra AuditoriaDataSource alrededor del DataSource que crea Spring Boot (Hikari),
 * de modo que JPA y cualquier otro componente usen siempre la version que informa
 * el usuario y la IP al trigger de auditoria.
 */
@Configuration
public class AuditoriaConfig {

    @Bean
    static BeanPostProcessor auditoriaDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource ds && !(bean instanceof AuditoriaDataSource)) {
                    return new AuditoriaDataSource(ds);
                }
                return bean;
            }
        };
    }
}
