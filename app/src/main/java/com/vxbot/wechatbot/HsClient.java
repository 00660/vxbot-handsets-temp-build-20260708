package com.vxbot.wechatbot;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public final class HsClient {
    private final int port;

    public HsClient(int port) {
        this.port = port;
    }

    public String command(String command) throws Exception {
        byte[] frame = commandBytes(command);
        return new String(frame, StandardCharsets.UTF_8);
    }

    public String streamCommand(String command) throws Exception {
        byte[] payload = command.getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            socket.setSoTimeout(15000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.writeInt(payload.length);
            out.write(payload);
            out.flush();
            DataInputStream in = new DataInputStream(socket.getInputStream());
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            while (true) {
                int len = in.readInt();
                if (len == 0) {
                    break;
                }
                if (len < 0 || len > 50 * 1024 * 1024) {
                    throw new IllegalStateException("bad frame length: " + len);
                }
                byte[] frame = new byte[len];
                in.readFully(frame);
                if (buffer.size() > 0) {
                    buffer.write('\n');
                }
                buffer.write(frame);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public byte[] commandBytes(String command) throws Exception {
        byte[] payload = command.getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            socket.setSoTimeout(10000);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.writeInt(payload.length);
            out.write(payload);
            out.flush();
            return readFrame(new DataInputStream(socket.getInputStream()));
        }
    }

    public boolean ping() {
        try {
            return "pong".equals(command("ping"));
        } catch (Exception ignored) {
            return false;
        }
    }

    public String healthLabel() {
        return ping() ? "端口响应" : "端口未响应";
    }

    public String tap(int x, int y) throws Exception {
        return HidBleClient.isEnabled() ? HidBleClient.tap(x, y) : inputCommand("tap x=" + x + " y=" + y);
    }

    public String swipe(int x1, int y1, int x2, int y2, int durationMs) throws Exception {
        return HidBleClient.isEnabled() ? HidBleClient.swipe(x1, y1, x2, y2, durationMs)
                : inputCommand("swipe x1=" + x1 + " y1=" + y1 + " x2=" + x2 + " y2=" + y2 + " dur=" + durationMs);
    }

    public String down(int x, int y) throws Exception {
        return HidBleClient.isEnabled() ? HidBleClient.down(x, y) : inputCommand("down x=" + x + " y=" + y);
    }

    public String up(int x, int y) throws Exception {
        return HidBleClient.isEnabled() ? HidBleClient.up() : inputCommand("up x=" + x + " y=" + y);
    }

    public String key(String name) throws Exception {
        if (name == null || !name.matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("Invalid key name");
        return HidBleClient.isEnabled() ? HidBleClient.key(name) : inputCommand("key " + name);
    }

    public String keyCode(int code) throws Exception {
        return HidBleClient.isEnabled() ? HidBleClient.keyCode(code) : inputCommand("key code=" + code);
    }

    public String keyChord(int modifiers, int code) throws Exception {
        return HidBleClient.keyChord(modifiers, code);
    }

    public String mouse(int buttons, int dx, int dy, int wheel) throws Exception {
        return HidBleClient.mouse(buttons, dx, dy, wheel);
    }

    public String mouseMove(int dx, int dy) throws Exception {
        return HidBleClient.mouseMove(dx, dy);
    }

    public String mouseButton(int buttons) throws Exception {
        return HidBleClient.mouseButton(buttons);
    }

    public String mouseClick(int button) throws Exception {
        return HidBleClient.mouseClick(button);
    }

    public String mouseScroll(int amount) throws Exception {
        return HidBleClient.mouseScroll(amount);
    }

    private String inputCommand(String value) throws Exception {
        String result = command(value);
        if (!"ok".equals(result)) throw new IOException("HS input failed: " + result);
        return result;
    }

    public String clipSet(String text) throws Exception {
        return command("clip_set " + (text == null ? "" : text));
    }

    public String startActivity(String component) throws Exception {
        return command("am_start n=" + component);
    }

    public String dumpActive() throws Exception {
        return command("dump_active");
    }

    public String info() throws Exception {
        return command("info");
    }

    public String stateTop() throws Exception {
        return command("state top");
    }

    public byte[] screenshotJpeg() throws Exception {
        return commandBytes("screenshot max=1 q=90 fmt=jpeg");
    }

    public String shell(String... args) throws Exception {
        StringBuilder builder = new StringBuilder("shell");
        if (args != null) {
            for (String arg : args) {
                if (arg == null || arg.isEmpty()) {
                    continue;
                }
                builder.append(' ').append(arg);
            }
        }
        return streamCommand(builder.toString());
    }

    public String settingsGet(String namespace, String key) throws Exception {
        return command("settings_get " + namespace + " " + key);
    }

    public String settingsPut(String namespace, String key, String value) throws Exception {
        return command("settings_put " + namespace + " " + key + " " + (value == null ? "" : value));
    }

    public String textInput(String text) throws Exception {
        return command("text " + (text == null ? "" : text));
    }

    public String setText(String selector, String value) throws Exception {
        String sel = selector == null ? "" : selector.trim();
        String prefix = sel.isEmpty() ? "" : sel + " ";
        return command("node_set_text " + prefix + "value=" + quote(value));
    }

    public String clickNode(String selector) throws Exception {
        return command("node_click " + selector);
    }

    public String focusNode(String selector) throws Exception {
        return command("node_focus " + selector);
    }

    public String waitForText(String text, long timeoutMs) throws Exception {
        return command("wait_for_text text=" + quote(text) + " match=exact timeout_ms=" + timeoutMs);
    }

    public String paste(String selector) throws Exception {
        String sel = selector == null ? "" : selector.trim();
        return sel.isEmpty() ? command("paste") : command("paste " + sel);
    }

    public String submit(String selector) throws Exception {
        String sel = selector == null ? "" : selector.trim();
        return sel.isEmpty() ? command("submit") : command("submit " + sel);
    }

    public static String quote(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private static byte[] readFrame(DataInputStream in) throws Exception {
        int len = in.readInt();
        if (len < 0 || len > 50 * 1024 * 1024) {
            throw new IllegalStateException("bad frame length: " + len);
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(len);
        byte[] chunk = new byte[Math.min(8192, Math.max(1, len))];
        int remaining = len;
        while (remaining > 0) {
            int read = in.read(chunk, 0, Math.min(chunk.length, remaining));
            if (read < 0) {
                throw new IllegalStateException("socket closed");
            }
            buffer.write(chunk, 0, read);
            remaining -= read;
        }
        return buffer.toByteArray();
    }

}
