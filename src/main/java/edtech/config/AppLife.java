package edtech.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

@WebListener
public class AppLife implements ServletContextListener {
    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        DbConfig.close();
    }
}