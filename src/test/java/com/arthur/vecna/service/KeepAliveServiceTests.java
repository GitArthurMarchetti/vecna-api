package com.arthur.vecna.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class KeepAliveServiceTests {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(KeepAliveService.class);

    @Test
    void pingsTheHealthEndpoint() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            new KeepAliveService("http://localhost:" + server.getAddress().getPort()).ping();
        } finally {
            server.stop(0);
        }
        assertEquals("/health", path.get());
    }

    @Test
    void survivesAFailedPing() {
        assertDoesNotThrow(() -> new KeepAliveService("http://localhost:1").ping());
    }

    @Test
    void onlyRunsOnRender() {
        runner.run(c -> assertEquals(0, c.getBeansOfType(KeepAliveService.class).size()));
        runner.withPropertyValues("RENDER_EXTERNAL_URL=http://localhost:1")
                .run(c -> assertEquals(1, c.getBeansOfType(KeepAliveService.class).size()));
    }
}
