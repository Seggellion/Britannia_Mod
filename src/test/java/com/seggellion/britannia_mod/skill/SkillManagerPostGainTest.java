package com.seggellion.britannia_mod.skill;

import com.seggellion.britannia_mod.server.http.BoundedHttp;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillManagerPostGainTest {
    @Test
    void oversizedSuccessfulResponseDoesNotNotifyQuestV2() throws Exception {
        AtomicBoolean notified = new AtomicBoolean();
        HttpURLConnection response = new StubConnection(200,
                new ByteArrayInputStream(new byte[64 * 1024 + 1]));

        assertThrows(BoundedHttp.ResponseTooLargeException.class,
                () -> SkillManager.consumeGainPostResponse(response, () -> notified.set(true)));

        assertFalse(notified.get());
    }

    @Test
    void successfulResponseIsConsumedBeforeQuestV2IsNotified() throws Exception {
        AtomicBoolean consumed = new AtomicBoolean();
        AtomicBoolean notified = new AtomicBoolean();
        InputStream body = new ByteArrayInputStream(new byte[] {1}) {
            @Override
            public void close() throws IOException {
                consumed.set(true);
                super.close();
            }
        };

        SkillManager.consumeGainPostResponse(new StubConnection(204, body), () -> {
            assertTrue(consumed.get());
            notified.set(true);
        });

        assertTrue(notified.get());
    }

    private static final class StubConnection extends HttpURLConnection {
        private final int status;
        private final InputStream body;

        private StubConnection(int status, InputStream body) throws Exception {
            super(URI.create("http://127.0.0.1/skill-gain").toURL());
            this.status = status;
            this.body = body;
        }

        @Override public int getResponseCode() { return status; }
        @Override public InputStream getInputStream() { return body; }
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public void connect() {}
    }
}
