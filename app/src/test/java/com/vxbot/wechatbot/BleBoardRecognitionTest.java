package com.vxbot.wechatbot;

import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class BleBoardRecognitionTest {
    @Test public void recognizesAdvertisedBoardNameWithoutCachedDeviceName() throws Exception {
        assertTrue(HidBleClient.isInputBoard(result("HS BLE HID Board", null)));
    }
    @Test public void recognizesControlServiceWithDifferentOrMissingName() throws Exception {
        assertTrue(HidBleClient.isInputBoard(result("输入板卡", 0xfff4)));
        assertTrue(HidBleClient.isInputBoard(result(null, 0xfff4)));
    }
    @Test public void ordinaryHidDeviceIsNotMistakenForInputBoard() throws Exception {
        assertFalse(HidBleClient.isInputBoard(result("普通键盘", 0x1812)));
    }
    @Test public void noBoardDoesNotInventLegacyAddressOrPairing() {
        HidBleClient.initialize(RuntimeEnvironment.getApplication());
        HidBleClient.setEnabled(false);
        assertNull(HidBleClient.currentAddress());
        assertFalse(HidBleClient.isPaired());
        assertTrue(HidBleClient.boardStatusLabel().contains("尚未识别"));
    }
    private ScanResult result(String name, Integer uuid) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (name != null) {
            byte[] text = name.getBytes(StandardCharsets.UTF_8);
            bytes.write(text.length+1); bytes.write(9); bytes.write(text);
        }
        if (uuid != null) { bytes.write(3); bytes.write(3); bytes.write(uuid & 255); bytes.write(uuid >> 8); }
        bytes.write(0);
        ScanRecord record = (ScanRecord) ScanRecord.class.getDeclaredMethod("parseFromBytes", byte[].class)
                .invoke(null, (Object) bytes.toByteArray());
        BluetoothDevice device = BluetoothAdapter.getDefaultAdapter().getRemoteDevice("02:11:22:33:44:55");
        return new ScanResult(device, record, -50, 1);
    }
}
