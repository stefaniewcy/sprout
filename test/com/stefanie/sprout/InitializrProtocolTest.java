package com.stefanie.sprout;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

public final class InitializrProtocolTest {
    public static void main(String[] args) throws Exception {
        AtomicReference<String> accept = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/metadata/client", exchange -> {
            accept.set(exchange.getRequestHeaders().getFirst("Accept"));
            byte[] body = "{\"bootVersion\":{\"default\":\"4.2.0\",\"values\":[{\"id\":\"4.2.0\",\"name\":\"4.2.0\"}]}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            Initializr.Metadata md = Initializr.load("http://127.0.0.1:" + server.getAddress().getPort());
            if (!"application/vnd.initializr.v2.3+json".equals(accept.get())) throw new AssertionError("Use the versioned metadata API to avoid legacy .RELEASE identifiers");
            if (!"4.2.0".equals(md.defaultBoot)) throw new AssertionError("Preserve modern version identifiers");
        } finally { server.stop(0); }
        System.out.println("PASS: versioned Initializr metadata protocol and modern Boot identifiers");
    }
}
