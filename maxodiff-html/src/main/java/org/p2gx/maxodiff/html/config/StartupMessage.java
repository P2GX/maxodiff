package org.p2gx.maxodiff.html.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Prints the address of the web page once the server is ready. */
@Component
public class StartupMessage {

    @EventListener
    public void printAddress(ApplicationReadyEvent event) {
        Environment environment = event.getApplicationContext().getEnvironment();
        String port = environment.getProperty("local.server.port");   // the port that is really in use
        if (port != null) {
            String contextPath = environment.getProperty("server.servlet.context-path", "");
            System.out.printf("%nmaxodiff is ready: %s%nPress Ctrl-C to stop the server.%n%n",
                    address(port, contextPath));
        }
    }

    static String address(String port, String contextPath) {
        return "http://localhost:" + port + contextPath + "/maxodiff";
    }
}