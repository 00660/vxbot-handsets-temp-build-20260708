package com.vxbot.wechatbot;

import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class HsInputRoutingTest {
    @Before public void setUp() {
        HidBleClient.initialize(RuntimeEnvironment.getApplication());
        HidBleClient.setEnabled(false);
    }
    @After public void tearDown() { HidBleClient.setEnabled(false); }

    @Test public void disabledSwitchUsesHsForTap() throws Exception {
        exchange("tap x=81 y=123", "ok", client -> client.tap(81, 123));
    }
    @Test public void disabledSwitchUsesHsForSwipe() throws Exception {
        exchange("swipe x1=10 y1=20 x2=30 y2=40 dur=450", "ok",
                client -> client.swipe(10, 20, 30, 40, 450));
    }
    @Test public void disabledSwitchUsesHsForPressAndRelease() throws Exception {
        exchange("down x=50 y=70", "ok", client -> client.down(50, 70));
        exchange("up x=50 y=70", "ok", client -> client.up(50, 70));
    }
    @Test public void disabledSwitchUsesHsForKeys() throws Exception {
        exchange("key BACK", "ok", client -> client.key("BACK"));
        exchange("key code=66", "ok", client -> client.keyCode(66));
    }
    @Test public void hsErrorStopsInput() throws Exception {
        exchange("tap x=-1 y=123", "ERR:OFF_SCREEN", client -> {
            IOException error = assertThrows(IOException.class, () -> client.tap(-1, 123));
            assertTrue(error.getMessage().contains("OFF_SCREEN"));
            return null;
        });
    }
    @Test public void enabledSwitchNeverFallsBackToHsWhenBleFails() throws Exception {
        BluetoothAdapter.getDefaultAdapter().disable();
        HidBleClient.setEnabled(true);
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(200);
            HsClient client = new HsClient(server.getLocalPort());
            assertThrows(IOException.class, () -> client.tap(10, 20));
            assertThrows(SocketTimeoutException.class, server::accept);
        }
    }
    @Test public void disabledSwitchRejectsDirectBleMouseAndKeyboardCalls() {
        assertThrows(IOException.class, () -> HidBleClient.mouseClick(1));
        assertThrows(IOException.class, () -> HidBleClient.keyChord(1, 29));
    }

    private interface InputCall { String run(HsClient client) throws Exception; }
    private void exchange(String expected, String response, InputCall call) throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(2000);
            CompletableFuture<Void> incoming = CompletableFuture.runAsync(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    DataInputStream in = new DataInputStream(socket.getInputStream());
                    int size = in.readInt();
                    byte[] command = new byte[size];
                    in.readFully(command);
                    assertEquals(expected, new String(command, StandardCharsets.UTF_8));
                    byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                    DataOutputStream out = new DataOutputStream(socket.getOutputStream());
                    out.writeInt(bytes.length);
                    out.write(bytes);
                    out.flush();
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            call.run(new HsClient(server.getLocalPort()));
            incoming.get(3, TimeUnit.SECONDS);
        }
    }
}
