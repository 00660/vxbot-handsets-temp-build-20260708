package com.vxbot.wechatbot;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** Runs only on the explicitly selected phone; all input targets the bot's own test screen. */
@RunWith(AndroidJUnit4.class)
public class PhoneVerificationTest {
    private static Context context;
    private static boolean wasPaused;
    private static boolean bleEnabled;

    @BeforeClass public static void pauseBot() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        wasPaused = BotRuntimeControls.isPaused(context);
        bleEnabled = BotConfig.load(context).useBleHidForTextInput;
        BotRuntimeControls.setPaused(context, true, "phone-verification");
    }
    @AfterClass public static void restoreBot() {
        HidBleClient.setEnabled(bleEnabled);
        BotRuntimeControls.setPaused(context, wasPaused, "phone-verification-finished");
    }
    @Test public void startupHasOneLauncherAndOneBluetoothSwitch() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.getPackageName());
        assertEquals(1, context.getPackageManager().queryIntentActivities(launcher, 0).size());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                assertEquals(1, countSwitch(activity.getWindow().getDecorView(), "蓝牙键盘、鼠标与触控输入"));
                assertEquals(1, countSwitch(activity.getWindow().getDecorView(), "狗头军师"));
            });
        }
        try (ActivityScenario<GoutouJunshiActivity> scenario = ActivityScenario.launch(GoutouJunshiActivity.class)) {
            scenario.onActivity(activity -> assertEquals(0, countEdits(activity.getWindow().getDecorView())));
        }
    }
    @Test public void actualBluetoothTouchKeyboardAndMouseReachOwnScreen() throws Exception {
        if (Build.VERSION.SDK_INT >= 31) {
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT));
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN));
        }
        HidBleClient.setEnabled(true);
        AtomicReference<EditText> editor = new AtomicReference<>();
        AtomicReference<Button> target = new AtomicReference<>();
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger mouseEvents = new AtomicInteger();
        try (ActivityScenario<GoutouJunshiActivity> scenario = ActivityScenario.launch(GoutouJunshiActivity.class)) {
            scenario.onActivity(activity -> {
                activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                LinearLayout root = new LinearLayout(activity) {
                    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) mouseEvents.incrementAndGet();
                        return super.dispatchGenericMotionEvent(event);
                    }
                    @Override public boolean dispatchTouchEvent(MotionEvent event) {
                        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) mouseEvents.incrementAndGet();
                        return super.dispatchTouchEvent(event);
                    }
                };
                root.setOrientation(LinearLayout.VERTICAL);
                root.setBackgroundColor(0xffeeeeee);
                root.setPadding(80, 100, 80, 100);
                EditText input = new EditText(activity); input.setSingleLine(true);
                input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
                editor.set(input);
                root.addView(input, new LinearLayout.LayoutParams(-1, 180));
                Button button = new Button(activity); button.setText("本机输入验证"); target.set(button);
                button.setOnClickListener(view -> clicks.incrementAndGet());
                root.addView(button, new LinearLayout.LayoutParams(-1, 180));
                activity.setContentView(root);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            HsClient hs = new HsClient(BotConfig.load(context).hsPort);
            int[] buttonCenter = center(scenario, target.get());
            hs.tap(buttonCenter[0], buttonCenter[1]);
            await(() -> clicks.get() == 1, "蓝牙触控没有点击本机验证按钮");
            int[] inputCenter = center(scenario, editor.get());
            hs.tap(inputCenter[0], inputCenter[1]);
            hs.keyCode(KeyEvent.KEYCODE_A);
            await(() -> "a".equalsIgnoreCase(text(scenario, editor.get())), "蓝牙键盘字符没有进入输入框");
            hs.keyChord(1, KeyEvent.KEYCODE_A);
            hs.keyCode(KeyEvent.KEYCODE_B);
            await(() -> "b".equalsIgnoreCase(text(scenario, editor.get())), "蓝牙组合键没有替换已选文字");
            hs.mouseMove(-80, -80); hs.mouseMove(80, 80); hs.mouseScroll(1); hs.mouseClick(1);
            await(() -> mouseEvents.get() > 0, "未观察到来自蓝牙鼠标的本机输入事件");

        }
    }
    @Test public void actualHsInputReachesOwnScreenWithBluetoothDisabled() throws Exception {
        HidBleClient.setEnabled(false);
        AtomicReference<Button> target = new AtomicReference<>();
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger keys = new AtomicInteger();
        AtomicInteger touchEvents = new AtomicInteger();
        AtomicBoolean focused = new AtomicBoolean();
        try (ActivityScenario<GoutouJunshiActivity> scenario = ActivityScenario.launch(GoutouJunshiActivity.class)) {
            scenario.onActivity(activity -> {
                activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                Button button = new Button(activity); button.setText("HS 服务输入验证");
                button.setOnClickListener(view -> clicks.incrementAndGet());
                button.setOnTouchListener((view, event) -> { touchEvents.incrementAndGet(); return false; });
                button.setOnKeyListener((view, code, event) -> {
                    if (code == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN) keys.incrementAndGet();
                    return true;
                });
                activity.setContentView(button); target.set(button);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            await(() -> { scenario.onActivity(activity -> focused.set(activity.hasWindowFocus())); return focused.get(); }, "本机测试窗口没有焦点");
            int[] point = center(scenario, target.get());
            HsClient hs = new HsClient(BotConfig.load(context).hsPort);
            hs.tap(point[0], point[1]);
            await(() -> clicks.get() == 1, "HS 点击未确认，触摸事件数=" + touchEvents.get() + "，点击数=" + clicks.get());
            hs.down(point[0], point[1]); SystemClock.sleep(80); hs.up(point[0], point[1]);
            await(() -> clicks.get() == 2, "HS 按下和释放未到达本机界面");
            scenario.onActivity(activity -> { target.get().setFocusableInTouchMode(true); target.get().requestFocus(); });
            hs.keyCode(KeyEvent.KEYCODE_ENTER);
            await(() -> keys.get() == 1, "HS 键盘事件未到达本机界面");
        }
    }
    @Test public void actualChatEndpointProducesValidatedStrategistResultWithoutSendingMessage() throws Exception {
        String session = "phone-verification-" + UUID.randomUUID();
        WxMessage message = new WxMessage(session, "本机验证", "你好，今天怎么样？", System.currentTimeMillis(), null);
        String id = hex(MessageDigest.getInstance("SHA-256").digest((session + "\u0000本机验证").getBytes(StandardCharsets.UTF_8)));
        File analysisFile = new File(context.getFilesDir(), "goutoujunshi/analysis/" + id + ".json");
        try {
            String reply = new GoutouJunshiClient().requestReply(context, BotConfig.load(context), message,
                    Collections.emptyList(), "", null);
            assertNotNull(reply);
            assertFalse(reply.trim().isEmpty());
            assertEquals("analyzed", GoutouJunshiStore.latestAnalysis(context, session, "本机验证").getString("status"));
        } finally {
            if (analysisFile.exists()) assertTrue("未清理本机验证分析", analysisFile.delete());
        }
    }
    private static int[] center(ActivityScenario<GoutouJunshiActivity> scenario, View view) {
        int[] point = new int[2];
        scenario.onActivity(activity -> { view.getLocationOnScreen(point); point[0] += view.getWidth()/2; point[1] += view.getHeight()/2; });
        return point;
    }
    private static String text(ActivityScenario<GoutouJunshiActivity> scenario, EditText editor) {
        AtomicReference<String> value = new AtomicReference<>("");
        scenario.onActivity(activity -> value.set(editor.getText().toString()));
        return value.get();
    }
    private static void await(BooleanSupplier condition, String failure) {
        long deadline = SystemClock.uptimeMillis() + 4000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(50);
        }
        fail(failure);
    }
    private static int countSwitch(View view, String label) {
        int count = view instanceof Switch && label.equals(((Switch)view).getText().toString()) ? 1 : 0;
        if (view instanceof ViewGroup) for (int i=0; i<((ViewGroup)view).getChildCount(); i++) count += countSwitch(((ViewGroup)view).getChildAt(i), label);
        return count;
    }
    private static int countEdits(View view) {
        int count = view instanceof EditText ? 1 : 0;
        if (view instanceof ViewGroup) for (int i=0; i<((ViewGroup)view).getChildCount(); i++) count += countEdits(((ViewGroup)view).getChildAt(i));
        return count;
    }
    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder();
        for (byte b : bytes) value.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
        return value.toString();
    }
}
