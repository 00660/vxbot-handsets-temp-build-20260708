package dev.handsets.daemon;

import android.app.UiAutomation;
import android.os.Looper;
import android.view.InputEvent;
import android.view.KeyEvent;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import java.lang.reflect.Proxy;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, shadows = InputAcceptanceTest.AutomationShadow.class)
public class InputAcceptanceTest {
    private Input input;
    @Before public void setUp() throws Exception {
        AutomationShadow.accepted = true; AutomationShadow.events = 0;
        Class<?> connection = Class.forName("android.app.IUiAutomationConnection");
        Object proxy = Proxy.newProxyInstance(connection.getClassLoader(), new Class<?>[]{connection},
                (instance, method, args) -> null);
        UiAutomation automation = (UiAutomation) UiAutomation.class.getConstructor(Looper.class, connection)
                .newInstance(Looper.getMainLooper(), proxy);
        input = new Input(automation);
    }
    @Test public void rejectedTouchIsReportedAsFailure() {
        AutomationShadow.accepted = false;
        assertThrows(IllegalStateException.class, () -> input.tap(10, 20));
    }
    @Test public void rejectedKeyIsReportedAsFailure() {
        AutomationShadow.accepted = false;
        assertThrows(IllegalStateException.class, () -> input.key(KeyEvent.KEYCODE_ENTER));
    }
    @Test public void acceptedTouchAndKeyIncludePressAndRelease() {
        input.tap(10, 20); input.key(KeyEvent.KEYCODE_ENTER);
        assertEquals(4, AutomationShadow.events);
    }
    @Implements(UiAutomation.class)
    public static class AutomationShadow {
        static boolean accepted;
        static int events;
        @Implementation protected boolean injectInputEvent(InputEvent event, boolean sync) {
            events++;
            return accepted;
        }
    }
}
