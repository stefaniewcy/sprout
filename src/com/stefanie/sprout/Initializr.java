package com.stefanie.sprout;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * start.spring.io 客户端：拉 metadata、下载 starter.zip、解压。
 * 全部走标准 JDK HTTP，不依赖 IDE 的网络栈，因此不受 IDE 代理配置影响。
 */
final class Initializr {

    static final String DEFAULT_SERVER = "https://start.spring.io";

    private Initializr() {
    }

    /** 一个可选项（版本 / 构建工具 / 依赖）。 */
    static final class Option {
        final String id;
        final String name;
        final String description;
        final String versionRange;
        final List<DocLink> links;

        Option(String id, String name) {
            this(id, name, "", "", List.of());
        }

        Option(String id, String name, String description, String versionRange, List<DocLink> links) {
            this.id = id;
            this.name = name == null || name.isEmpty() ? id : name;
            this.description = description == null ? "" : description;
            this.versionRange = versionRange == null ? "" : versionRange;
            this.links = List.copyOf(links);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    record DocLink(String title, String href) {}

    /** 依赖分组。 */
    static final class Group {
        final String name;
        final List<Option> items = new ArrayList<>();

        Group(String name) {
            this.name = name;
        }
    }

    /** metadata/client 的解析结果。 */
    static final class Metadata {
        final List<Option> bootVersions = new ArrayList<>();
        final List<Option> javaVersions = new ArrayList<>();
        final List<Option> types = new ArrayList<>();
        final List<Option> languages = new ArrayList<>();
        final List<Option> packagings = new ArrayList<>();
        final List<Group> groups = new ArrayList<>();

        String defaultBoot;
        String defaultJava;
        String defaultType;
        String defaultLanguage;
        String defaultPackaging;

        Option find(List<Option> list, String id) {
            for (Option o : list) {
                if (o.id.equals(id)) {
                    return o;
                }
            }
            return list.isEmpty() ? null : list.get(0);
        }
    }

    // ---------------------------------------------------------------- metadata

    static Metadata load(String server) throws IOException, InterruptedException {
        String body = get(server + "/metadata/client");
        return parseMetadata(body);
    }

    private static String get(String url) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.initializr.v2.3+json")
                .header("User-Agent", "sprout-idea-plugin")
                .GET()
                .build();
        HttpResponse<String> resp = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + resp.statusCode() + " from " + url);
        }
        return resp.body();
    }

    @SuppressWarnings("unchecked")
    private static Metadata parseMetadata(String json) {
        Object root = Json.parse(json);
        Metadata md = new Metadata();
        if (!(root instanceof Map)) {
            return md;
        }
        Map<String, Object> map = (Map<String, Object>) root;

        readRange(map.get("bootVersion"), md.bootVersions, v -> md.defaultBoot = v);
        readRange(map.get("javaVersion"), md.javaVersions, v -> md.defaultJava = v);
        readRange(map.get("type"), md.types, v -> md.defaultType = v);
        readRange(map.get("language"), md.languages, v -> md.defaultLanguage = v);
        readRange(map.get("packaging"), md.packagings, v -> md.defaultPackaging = v);

        Object deps = map.get("dependencies");
        if (deps instanceof Map) {
            Object values = ((Map<String, Object>) deps).get("values");
            if (values instanceof List) {
                for (Object g : (List<Object>) values) {
                    if (!(g instanceof Map)) {
                        continue;
                    }
                    Map<String, Object> gm = (Map<String, Object>) g;
                    Group group = new Group(str(gm.get("name")));
                    Object items = gm.get("values");
                    if (items instanceof List) {
                        for (Object it : (List<Object>) items) {
                            if (!(it instanceof Map)) {
                                continue;
                            }
                            Map<String, Object> im = (Map<String, Object>) it;
                            String id = str(im.get("id"));
                            if (id != null && !id.isEmpty()) {
                                List<DocLink> links = new ArrayList<>();
                                if (im.get("_links") instanceof Map<?, ?> linkMap) {
                                    for (Map.Entry<?, ?> link : linkMap.entrySet()) {
                                        List<?> entries = link.getValue() instanceof List<?> list ? list : List.of(link.getValue());
                                        for (Object value : entries) {
                                            if (value instanceof Map<?, ?> info && info.get("href") instanceof String href) {
                                                String title = info.get("title") instanceof String text ? text : link.getKey().toString();
                                                links.add(new DocLink(title, href));
                                            }
                                        }
                                    }
                                }
                                group.items.add(new Option(id, str(im.get("name")), str(im.get("description")), str(im.get("versionRange")), links));
                            }
                        }
                    }
                    if (!group.items.isEmpty()) {
                        md.groups.add(group);
                    }
                }
            }
        }
        return md;
    }

    @SuppressWarnings("unchecked")
    private static void readRange(Object node, List<Option> out, java.util.function.Consumer<String> defaultSink) {
        if (!(node instanceof Map)) {
            return;
        }
        Map<String, Object> m = (Map<String, Object>) node;
        defaultSink.accept(str(m.get("default")));
        Object values = m.get("values");
        if (values instanceof List) {
            for (Object v : (List<Object>) values) {
                if (!(v instanceof Map)) {
                    continue;
                }
                Map<String, Object> vm = (Map<String, Object>) v;
                String id = str(vm.get("id"));
                if (id != null && !id.isEmpty()) {
                    out.add(new Option(id, str(vm.get("name"))));
                }
            }
        }
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    // ---------------------------------------------------------------- generate

    static byte[] starterZip(String server, Map<String, String> params) throws IOException, InterruptedException {
        StringBuilder q = new StringBuilder(server).append("/starter.zip?");
        boolean first = true;
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (e.getValue() == null) {
                continue;
            }
            if (!first) {
                q.append('&');
            }
            first = false;
            q.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(q.toString()))
                .timeout(Duration.ofSeconds(90))
                .header("User-Agent", "sprout-idea-plugin")
                .GET()
                .build();
        HttpResponse<byte[]> resp = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() / 100 != 2) {
            String detail = new String(resp.body(), StandardCharsets.UTF_8);
            if (detail.length() > 500) {
                detail = detail.substring(0, 500);
            }
            throw new IOException("start.spring.io 返回 HTTP " + resp.statusCode() + "\n" + detail);
        }
        return resp.body();
    }

    /**
     * 解压 starter.zip 到 target。starter.zip 里通常有一层 baseDir 目录，
     * 这里会自动脱掉那一层，让文件直接落在项目根目录。
     */
    static void unzip(byte[] zip, Path target) throws IOException {
        Files.createDirectories(target);
        // Files.move cannot rename a non-empty directory across Windows volumes.
        // Stage inside the destination so extraction and final moves share a filesystem.
        Path tmp = Files.createTempDirectory(target.toAbsolutePath().normalize(), ".sprout-");
        try {
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    Path dest = tmp.resolve(entry.getName()).normalize();
                    if (!dest.startsWith(tmp)) {
                        throw new IOException("非法的 zip 条目: " + entry.getName());
                    }
                    if (entry.isDirectory()) {
                        Files.createDirectories(dest);
                    } else {
                        Files.createDirectories(dest.getParent());
                        try (OutputStream os = Files.newOutputStream(dest)) {
                            copy(zis, os);
                        }
                    }
                    zis.closeEntry();
                }
            }
            moveContents(tmp, target);
        } finally {
            deleteRecursively(tmp);
        }
    }

    private static void moveContents(Path from, Path to) throws IOException {
        List<Path> children = new ArrayList<>();
        try (java.util.stream.Stream<Path> s = Files.list(from)) {
            s.forEach(children::add);
        }
        Path source = from;
        // 只有一层目录时脱壳
        if (children.size() == 1 && Files.isDirectory(children.get(0))) {
            source = children.get(0);
            children.clear();
            try (java.util.stream.Stream<Path> s = Files.list(source)) {
                s.forEach(children::add);
            }
        }
        for (Path child : children) {
            Path dest = to.resolve(child.getFileName().toString());
            if (Files.exists(dest)) {
                deleteRecursively(dest);
            }
            Files.move(child, dest, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
    }

    static void deleteRecursively(Path p) {
        try {
            if (!Files.exists(p)) {
                return;
            }
            try (java.util.stream.Stream<Path> s = Files.walk(p)) {
                s.sorted(Comparator.reverseOrder()).forEach(x -> {
                    try {
                        Files.deleteIfExists(x);
                    } catch (IOException ignored) {
                    }
                });
            }
        } catch (IOException ignored) {
        }
    }

    /** 组一份默认参数，避免调用处散落字符串。 */
    static Map<String, String> params() {
        return new LinkedHashMap<>();
    }
}
