package org.bupt.bysj.auth;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Runs a private Redis process on a random port, never the developer's Redis database. */
abstract class RedisTestSupport {
    private static final int PORT;
    static {
        try {
            try (var socket = new ServerSocket(0)) { PORT = socket.getLocalPort(); }
            String executable = System.getenv().getOrDefault("REDIS_SERVER", "redis-server");
            Path directory = Files.createTempDirectory("bysj-test-redis-");
            Path config = directory.resolve("redis.conf");
            Files.writeString(config, "bind 127.0.0.1\nport " + PORT + "\nsave \"\"\nappendonly no\n");
            Process process = new ProcessBuilder(executable, config.toString()).directory(directory.toFile())
                    .redirectErrorStream(true).redirectOutput(directory.resolve("redis.log").toFile()).start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                process.destroy();
                try { if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly(); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            }));
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (true) {
                if (!process.isAlive()) throw new IllegalStateException("Test Redis exited: " + directory.resolve("redis.log"));
                try (var socket = new Socket("127.0.0.1", PORT)) { break; }
                catch (java.io.IOException ex) {
                    if (System.nanoTime() > deadline) throw ex;
                    Thread.sleep(50);
                }
            }
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(new IllegalStateException("Set REDIS_SERVER to a redis-server executable for isolated tests", ex));
        }
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> PORT);
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.data.redis.database", () -> 0);
    }
}
