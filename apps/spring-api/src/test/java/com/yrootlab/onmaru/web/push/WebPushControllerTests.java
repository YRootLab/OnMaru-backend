package com.yrootlab.onmaru.web.push;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class WebPushControllerTests {
    @Test
    void limitsDestinationsAndRequiresBrowserKeys() {
        var key = "BA" + "A".repeat(85);
        var auth = "A".repeat(22);
        var url = "https://fcm.googleapis.com/fcm/send/test";
        assertThat(WebPushController.valid(new WebPushController.Device(url, key, auth))).isTrue();
        for (var invalid : new String[]{"http://localhost/test", "https://fcm.googleapis.com.example.org/test",
                "https://fcm.googleapis.com@localhost/test", "https://fcm.googleapis.com:9000/test"}) {
            assertThat(WebPushController.valid(new WebPushController.Device(invalid, key, auth))).isFalse();
        }
        assertThat(WebPushController.valid(new WebPushController.Device(url, null, null))).isFalse();
    }
}
