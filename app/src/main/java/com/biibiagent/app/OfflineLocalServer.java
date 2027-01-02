package com.biibiagent.app;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Tiny loopback HTTP server exposing downloaded m4s files with Range support for offline playback. */
final class OfflineLocalServer {
    private static final Map<String, File> FILES = new ConcurrentHashMap<>();
    private static final AtomicInteger SEQ = new AtomicInteger(1);
    private static ServerSocket server;
    private static int port;

    private OfflineLocalServer() {
    }

    static synchronized String urlFor(File file) {
        if (file == null || !file.exists() || file.length() <= 0L) return "";
        try {
            ensureStarted();
        } catch (Throwable ignored) {
        }
        if (port <= 0) return "";
        String id = "f" + SEQ.getAndIncrement();
        FILES.put(id, file);
        return "http://127.0.0.1:" + port + "/o/" + id;
    }

    private static void ensureStarted() throws Exception {
        if (server != null && port > 0) return;
        server = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
        port = server.getLocalPort();
        Thread accept = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!server.isClosed()) {
                    try {
                        final Socket socket = server.accept();
                        Thread worker = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                serve(socket);
                            }
                        }, "biibiagent-offline-http");
                        worker.setDaemon(true);
                        worker.start();
                    } catch (Throwable ignored) {
                        if (server.isClosed()) break;
                    }
                }
            }
        }, "biibiagent-offline-http-accept");
        accept.setDaemon(true);
        accept.start();
    }

    private static void serve(Socket socket) {
        try {
            socket.setSoTimeout(15000);
            BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
            StringBuilder head = new StringBuilder();
            int prev3 = 0, prev2 = 0, prev1 = 0, c;
            while ((c = in.read()) != -1) {
                head.append((char) c);
                if (head.length() > 16384) break;
                if (prev3 == '\r' && prev2 == '\n' && prev1 == '\r' && c == '\n') break;
                prev3 = prev2;
                prev2 = prev1;
                prev1 = c;
            }
            String[] lines = head.toString().split("\r\n");
            if (lines.length == 0) return;
            String[] req = lines[0].split(" ");
            if (req.length < 2) return;
            boolean isHead = "HEAD".equalsIgnoreCase(req[0]);
            String path = req[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);
            String id = path.startsWith("/o/") ? path.substring(3) : "";
            File file = FILES.get(id);
            OutputStream out = socket.getOutputStream();
            if (file == null || !file.exists()) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes("US-ASCII"));
                out.flush();
                return;
            }
            long total = file.length();
            long start = 0L;
            long end = total - 1L;
            boolean ranged = false;
            for (int i = 1; i < lines.length; i += 1) {
                String line = lines[i];
                int colon = line.indexOf(':');
                if (colon <= 0) continue;
                String name = line.substring(0, colon).trim();
                if (!"Range".equalsIgnoreCase(name)) continue;
                String value = line.substring(colon + 1).trim();
                if (!value.startsWith("bytes=")) continue;
                String spec = value.substring(6).split(",")[0].trim();
                int dash = spec.indexOf('-');
                if (dash < 0) continue;
                try {
                    String a = spec.substring(0, dash).trim();
                    String b = spec.substring(dash + 1).trim();
                    if (a.isEmpty()) {
                        long suffix = Long.parseLong(b);
                        start = Math.max(0L, total - suffix);
                    } else {
                        start = Long.parseLong(a);
                    }
                    if (!b.isEmpty() && !a.isEmpty()) end = Math.min(total - 1L, Long.parseLong(b));
                    ranged = true;
                } catch (Throwable ignored) {
                }
            }
            if (start < 0L) start = 0L;
            if (start >= total) {
                out.write(("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */" + total
                    + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
                out.flush();
                return;
            }
            if (end < start || end >= total) end = total - 1L;
            long length = end - start + 1L;
            String mime = file.getName().endsWith(".m4a") || file.getName().startsWith("audio") ? "audio/mp4" : "video/mp4";
            StringBuilder resp = new StringBuilder();
            resp.append(ranged ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            resp.append("Content-Type: ").append(mime).append("\r\n");
            resp.append("Accept-Ranges: bytes\r\n");
            if (ranged) resp.append("Content-Range: bytes ").append(start).append("-").append(end).append("/").append(total).append("\r\n");
            resp.append("Content-Length: ").append(length).append("\r\n");
            resp.append("Connection: close\r\n\r\n");
            out.write(resp.toString().getBytes("US-ASCII"));
            if (!isHead) {
                try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                    raf.seek(start);
                    byte[] buffer = new byte[65536];
                    long left = length;
                    while (left > 0L) {
                        int read = raf.read(buffer, 0, (int) Math.min(buffer.length, left));
                        if (read <= 0) break;
                        out.write(buffer, 0, read);
                        left -= read;
                    }
                }
            }
            out.flush();
        } catch (Throwable ignored) {
        } finally {
            try { socket.close(); } catch (Throwable ignored) {}
        }
    }
}
