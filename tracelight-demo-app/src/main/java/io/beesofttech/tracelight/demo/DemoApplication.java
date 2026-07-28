package io.beesofttech.tracelight.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

// scanBasePackages also covers the "third-party" tracelight-demo-lib package, so its @Service
// (a reactive-internals @Trace) is picked up and can be nested inside the request flow.
@SpringBootApplication(scanBasePackages = {
        "io.beesofttech.tracelight.demo",
        "io.beesofttech.tracelight.demolib"
})
@EnableScheduling // for the @Scheduled ReportJob that demonstrates @Trace on non-HTTP code
public class DemoApplication {
    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}
