package com.vxbot.wechatbot;

import android.app.Application;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class GoutouJunshiFlowTest {
    private Context context;
    private MockWebServer server;
    private BotConfig config;
    private WxMessage message;

    @Before public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        server = new MockWebServer(); server.start();
        BotConfig.prefs(context).edit().clear()
                .putString("chatEndpoint", server.url("/v1/chat/completions").toString())
                .putString("model", "test-model").putString("apiKey", "test-key")
                .putString("systemPrompt", "说话简洁，不编造经历")
                .putBoolean("enableGoutouJunshi", true)
                .putString("goutouStrategyEndpoint", "http://127.0.0.1:1/obsolete")
                .putString("goutouStrategyModel", "obsolete-model").apply();
        config = BotConfig.load(context);
        message = new WxMessage("测试会话", "小王", "你好", 1, null);
    }
    @After public void tearDown() throws Exception { server.shutdown(); }

    @Test public void oneRequestUsesExistingConfigAndReturnsFirstRankedReply() throws Exception {
        enqueue(analysis(true).put("candidates", new JSONArray()
                .put(candidate("嗨，今天怎么样？")).put(candidate("你好呀"))));
        assertEquals("嗨，今天怎么样？", reply());
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("/v1/chat/completions", request.getPath());
        assertEquals("Bearer test-key", request.getHeader("Authorization"));
        JSONObject payload = new JSONObject(request.getBody().readUtf8());
        assertEquals("test-model", payload.getString("model"));
        assertTrue(payload.getJSONArray("messages").getJSONObject(0).getString("content").contains("不编造经历"));
        assertEquals(1, server.getRequestCount());
        JSONObject saved = GoutouJunshiStore.latestAnalysis(context, message.sessionName, message.senderName);
        assertEquals("嗨，今天怎么样？", saved.getString("selected"));
        assertFalse(saved.getJSONArray("candidates").getJSONObject(0).has("score"));
        assertFalse(GoutouJunshiStore.report(saved).contains("匹配度"));
        assertFalse(config.saveGoutouJunshiHistory);
    }
    @Test public void noReplyDecisionDoesNotGenerateReply() throws Exception {
        enqueue(analysis(false));
        assertEquals("__GOUTOU_NO_REPLY__", reply());
        assertEquals(1, server.getRequestCount());
        assertTrue(GoutouJunshiStore.latestAnalysis(context, message.sessionName, message.senderName).isNull("selected"));
    }
    @Test public void explicitBoundarySkipsModelRequest() throws Exception {
        message = new WxMessage("测试会话", "小王", "不要再联系我", 1, null);
        assertEquals("__GOUTOU_NO_REPLY__", reply());
        assertEquals(0, server.getRequestCount());
    }
    @Test public void invalidDecisionStopsInsteadOfFallingBackToOrdinaryChat() throws Exception {
        enqueue(analysis(true).put("reply_now", "true"));
        assertThrows(IllegalArgumentException.class, () -> new ChatClient().requestReply(context, config,
                message, Collections.emptyList(), new MessageRouter.Route(MessageRouter.Kind.TEXT, "")));
        assertEquals(1, server.getRequestCount());
        assertEquals("failed", GoutouJunshiStore.latestAnalysis(context, message.sessionName, message.senderName).getString("status"));
        assertTrue(GoutouJunshiStore.latestSummary(context).contains("分析失败"));
    }
    @Test public void serverFailureStopsWithoutSecondRequest() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThrows(IllegalStateException.class, this::reply);
        assertEquals(1, server.getRequestCount());
    }
    @Test public void malformedJsonIsNotSentAsReply() throws Exception {
        server.enqueue(new MockResponse().setBody("{broken"));
        assertThrows(Exception.class, this::reply);
        assertEquals(1, server.getRequestCount());
    }
    @Test public void noReplyWithCandidatesIsRejected() throws Exception {
        enqueue(analysis(false).put("candidates", new JSONArray().put(candidate("你好"))));
        assertThrows(IllegalArgumentException.class, this::reply);
    }
    @Test public void duplicateCandidatesAreRejected() throws Exception {
        enqueue(analysis(true).put("candidates", new JSONArray().put(candidate("你好")).put(candidate("你好"))));
        assertThrows(IllegalArgumentException.class, this::reply);
    }
    @Test public void historyFiltersOtherSendersAndKeepsCurrentMessageAfterSameBotText() throws Exception {
        enqueue(analysis(true));
        new GoutouJunshiClient().requestReply(context, config, message, Arrays.asList(
                "user:小李:不属于这个联系人的消息", "bot:机器人:其他人的回复",
                "user:小王:上一条", "bot:机器人:你好"), "", null);
        JSONObject payload = new JSONObject(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
        JSONObject input = new JSONObject(payload.getJSONArray("messages").getJSONObject(1).getString("content"));
        JSONArray transcript = input.getJSONArray("transcript");
        assertFalse(transcript.toString().contains("不属于"));
        assertFalse(transcript.toString().contains("其他人的回复"));
        assertEquals(3, transcript.length());
        assertEquals("other", transcript.getJSONObject(2).getString("speaker"));
        assertEquals("你好", transcript.getJSONObject(2).getString("text"));
    }
    @Test public void analysisScreenContainsNoConfigurationInputs() {
        GoutouJunshiActivity activity = Robolectric.buildActivity(GoutouJunshiActivity.class).setup().get();
        assertEquals(0, editCount(activity.getWindow().getDecorView()));
        activity.finish();
    }
    private int editCount(View view) {
        int count = view instanceof EditText ? 1 : 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) count += editCount(group.getChildAt(i));
        }
        return count;
    }
    private String reply() throws Exception {
        return new GoutouJunshiClient().requestReply(context, config, message, Collections.emptyList(), "", null);
    }
    private JSONObject candidate(String text) throws Exception {
        return new JSONObject().put("text", text).put("reason", "承接当前问候").put("tradeoff", "不继续追问未知情况");
    }
    private JSONObject analysis(boolean reply) throws Exception {
        return new JSONObject().put("strategy", "承接").put("reply_now", reply)
                .put("facts", new JSONArray().put("对方发来问候")).put("unknowns", new JSONArray())
                .put("best_action", "简短回应").put("detail", "只根据已收到的问候判断")
                .put("candidates", reply ? new JSONArray().put(candidate("你好呀")) : new JSONArray());
    }
    private void enqueue(JSONObject analysis) throws Exception {
        JSONObject body = new JSONObject().put("choices", new JSONArray().put(new JSONObject()
                .put("message", new JSONObject().put("content", analysis.toString()))));
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString()));
    }
}
