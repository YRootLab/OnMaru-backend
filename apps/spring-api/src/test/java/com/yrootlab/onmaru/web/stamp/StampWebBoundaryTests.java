package com.yrootlab.onmaru.web.stamp;

import com.yrootlab.onmaru.OnMaruApplication;
import com.yrootlab.onmaru.identity.oauth.InMemoryIdentityStore;
import com.yrootlab.onmaru.identity.oauth.SessionRecord;
import com.yrootlab.onmaru.identity.oauth.TokenHasher;
import com.yrootlab.onmaru.stamp.CheckInPlaceLookup;
import com.yrootlab.onmaru.stamp.InMemoryStampStore;
import com.yrootlab.onmaru.stamp.VerifiedPlace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = {OnMaruApplication.class, StampWebBoundaryTests.TestStampConfiguration.class},
        properties = "onmaru.secrets.source=fake")
@AutoConfigureMockMvc
class StampWebBoundaryTests {

    private static final String SESSION = "stamp-member-session";
    private static final String PLACE = "p-bukchon-house";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InMemoryIdentityStore identityStore;

    @Autowired
    private InMemoryStampStore stampStore;

    @Autowired
    private TestStampPlaceLookup placeLookup;

    @Autowired
    private Clock clock;

    private final TokenHasher hasher = new TokenHasher("fake-oauth-client-secret-current");

    @Autowired
    private com.yrootlab.onmaru.stamp.LocalStampRewards rewards;

    private UUID account;

    @BeforeEach
    void setUp() {
        identityStore.clear();
        stampStore.clear();
        placeLookup.clear();
        var memberId = identityStore.createMember(clock.instant());
        account = memberId;
        identityStore.saveSession(new SessionRecord(
                hasher.hash(SESSION), memberId, clock.instant(), clock.instant(), clock.instant().plusSeconds(3600)));
        placeLookup.put(PLACE, "kr-11-jongno-bukchon", 42);
    }

    private org.springframework.test.web.servlet.ResultActions rewardPut(String route, String body, String key)
            throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/v1/me/stamp-rewards/" + route)
                .cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION),
                        new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token"))
                .header("X-CSRF-TOKEN", "csrf-token").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void malformedSelectionCannotClearEquipmentOrReuseAKeyForAnotherWrite() throws Exception {
        for (int i = 0; i < 30; i++) rewards.credit(account, clock.instant().minusSeconds(i * 86400L));
        rewards.change(account, com.yrootlab.onmaru.stamp.StampRewards.Change.claim("smile_profile", true), clock.instant());
        String path = "equipment/PROFILE";
        for (String body : java.util.List.of("{}", "null", "{", "{\"code\":false}", "{\"code\":null,\"memberId\":1}")) {
            rewardPut(path, body, UUID.randomUUID().toString()).andExpect(status().isBadRequest());
        }
        rewardPut(path, "{\"code\":null}", "invalid").andExpect(status().isBadRequest());
        String key = UUID.randomUUID().toString();
        rewardPut(path, "{\"code\":\"smile_profile\"}", key).andExpect(status().isOk());
        rewardPut(path, "{\"code\":null}", key).andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/me/stamp-rewards").cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION)))
                .andExpect(jsonPath("$.rewards[0].equipped").value(true));
    }

    @Test
    void playbackSeparatesInvalidInputFromMissingStoriesAndUnavailableCatalog() throws Exception {
        String body = "{\"sessionId\":\"%s\",\"storyId\":\"odii-story-unknown\",\"positionSeconds\":%d}";
        rewardPut("listening", body.formatted(UUID.randomUUID(), -1), UUID.randomUUID().toString())
                .andExpect(status().isBadRequest());
        rewardPut("listening", body.formatted("000000000-000-0000-0000-000000000000", 0), UUID.randomUUID().toString())
                .andExpect(status().isBadRequest());
        rewardPut("listening", body.replace("odii-story-unknown", "invalid").formatted(UUID.randomUUID(), 0),
                UUID.randomUUID().toString()).andExpect(status().isNotFound());
        // The local test profile has no active Odii dataset.
        rewardPut("listening", body.formatted(UUID.randomUUID(), 0), UUID.randomUUID().toString())
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
        mockMvc.perform(get("/api/v1/me/stamp-rewards").cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION)))
                .andExpect(jsonPath("$.visitDays").value(0));
    }

    @Test
    void appVisitRequiresSessionAndCsrfAndRejectsClientDates() throws Exception {
        String path = "/api/v1/me/stamp-rewards/visit";
        var auth = new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION);
        var csrf = new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token");
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).cookie(csrf).header("X-CSRF-TOKEN", "csrf-token")
                .header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path).cookie(auth, csrf).header("X-CSRF-TOKEN", "csrf-token")
                .header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"2020-01-01\"}"))
                .andExpect(status().isBadRequest());
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post(path).cookie(auth, csrf).header("X-CSRF-TOKEN", "csrf-token")
                    .header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.visitDays").value(1))
                    .andExpect(jsonPath("$.creditedToday").value(true));
        }
    }

    @Test
    void rewardsArePrivateIdempotentAndIndependentOfAwards() throws Exception {
        String path = "/api/v1/me/stamp-rewards";
        var auth = new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION);
        var csrf = new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token");
        mockMvc.perform(get("/api/v1/stamps/eligibility").param("placeIds", PLACE+",p-unknown"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].regionCodes[0]").value("stamp_bukchon"));
        mockMvc.perform(get("/api/v1/stamps/eligibility").param("placeIds", PLACE+","+PLACE))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        String claim = "/api/v1/me/rewards/smile_profile/claim";
        mockMvc.perform(post(claim).cookie(auth)).andExpect(status().isForbidden());
        mockMvc.perform(post(claim).cookie(auth, csrf).header("X-CSRF-TOKEN","csrf-token")
                .header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"equip\":true}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REWARD_LOCKED"));
        for (int i = 1; i < 30; i++) rewards.credit(account, clock.instant().minusSeconds(i * 86400L));
        checkIn(PLACE, UUID.randomUUID().toString(), 37.5826, 126.9831, 10).andExpect(status().isCreated());
        mockMvc.perform(get(path).cookie(auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.visitDays").value(30)).andExpect(jsonPath("$.creditedToday").value(true))
                .andExpect(jsonPath("$.rewards[0].state").value("AVAILABLE"));
        String key = UUID.randomUUID().toString();
        for (int i=0; i<2; i++) {
            mockMvc.perform(post(claim).cookie(auth,csrf).header("X-CSRF-TOKEN","csrf-token")
                    .header("Idempotency-Key",key).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"equip\":true}")).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.rewards[0].equipped").value(true));
        }
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path+"/equipment/PROFILE")
                .cookie(auth,csrf).header("X-CSRF-TOKEN","csrf-token").header("Idempotency-Key",UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rewards[0].equipped").value(false));
    }

    @Test
    void stampSwaggerIncludesProgressAndAudio() throws Exception {
        mockMvc.perform(get("/v3/api-docs/06-stamp-book")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/me/stamp-rewards'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/me/stamp-rewards/listening'].put").exists())
                .andExpect(jsonPath("$.components.securitySchemes.cookieAuth.name").value("__Host-onmaru-session"));
    }

    @Test
    void publicCatalogAndPrivateBookHaveSeparatePrivacyBoundaries() throws Exception {
        mockMvc.perform(get("/api/v1/stamps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value("1.3"))
                .andExpect(jsonPath("$.stamps.length()").value(12))
                .andExpect(jsonPath("$.stamps[0].code").value("stamp_bukchon"))
                .andExpect(jsonPath("$.stamps[0].collected").doesNotExist());

        mockMvc.perform(get("/api/v1/me/stamp-book"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));

        mockMvc.perform(get("/api/v1/me/stamp-book")
                        .cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.summary.collectedCount").value(0))
                .andExpect(jsonPath("$.stamps.length()").value(12));
    }

    @Test
    void createsReplaysAndDeduplicatesCheckInsWithoutEchoingCoordinates() throws Exception {
        var key = "00000000-0000-0000-0000-000000000262";
        checkIn(PLACE, key, 37.5826, 126.9831, 18.4)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/v1/check-ins/")))
                .andExpect(jsonPath("$.checkIn.alreadyCheckedIn").value(false))
                .andExpect(jsonPath("$.checkIn.distanceMeters").value(42))
                .andExpect(jsonPath("$.newAwards[0].code").value("stamp_bukchon"))
                .andExpect(jsonPath("$.latitude").doesNotExist())
                .andExpect(jsonPath("$.longitude").doesNotExist())
                .andExpect(jsonPath("$.accuracyMeters").doesNotExist());

        checkIn(PLACE, key, 37.5826, 126.9831, 18.4)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checkIn.alreadyCheckedIn").value(false))
                .andExpect(jsonPath("$").value(not("")));

        checkIn(PLACE, "00000000-0000-0000-0000-000000000263", 37.5826, 126.9831, 18.4)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn.alreadyCheckedIn").value(true))
                .andExpect(jsonPath("$.newAwards.length()").value(0));
    }

    @Test
    void validatesAuthenticationCsrfIdempotencyAndLocationFailures() throws Exception {
        mockMvc.perform(post("/api/v1/places/{placeId}/check-ins", PLACE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(37.5826, 126.9831, 18.4))
                        .cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token"))
                        .header("X-CSRF-TOKEN", "csrf-token")
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/places/{placeId}/check-ins", PLACE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(37.5826, 126.9831, 18.4))
                        .cookie(new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION))
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.schemaVersion").value("1.3"))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));

        checkIn(PLACE, null, 37.5826, 126.9831, 18.4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_MISSING"));
        checkIn(PLACE, "not-a-uuid", 37.5826, 126.9831, 18.4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_INVALID"));
        checkIn(PLACE, UUID.randomUUID().toString(), 91, 126.9831, 18.4)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.field").value("latitude"));

        mockMvc.perform(post("/api/v1/places/{placeId}/check-ins", PLACE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"latitude":37.5826,"longitude":126.9831,"accuracyMeters":18.4,"memberId":"leak"}
                                """)
                        .cookie(
                                new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION),
                                new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token"))
                        .header("X-CSRF-TOKEN", "csrf-token")
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        checkIn("p-not-found", UUID.randomUUID().toString(), 37.5826, 126.9831, 18.4)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        checkIn(PLACE, UUID.randomUUID().toString(), 37.5826, 126.9831, 101)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("LOCATION_ACCURACY_TOO_LOW"));

        placeLookup.put("p-far", "kr-11-jongno", 319);
        checkIn("p-far", UUID.randomUUID().toString(), 37.5826, 126.9831, 20)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUTSIDE_CHECK_IN_RADIUS"))
                .andExpect(jsonPath("$.details.allowedRadiusMeters").value(200))
                .andExpect(jsonPath("$.details.distanceMeters").doesNotExist());

        mockMvc.perform(post("/api/v1/places/{placeId}/check-ins", PLACE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accuracyMeters\":18.4}")
                        .cookie(
                                new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION),
                                new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token"))
                        .header("X-CSRF-TOKEN", "csrf-token")
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.field").value("latitude"));
    }

    @Test
    void rejectsIdempotencyConflictAndMapsTemporaryFailure() throws Exception {
        var key = "00000000-0000-0000-0000-000000000264";
        checkIn(PLACE, key, 37.5826, 126.9831, 18.4).andExpect(status().isCreated());
        checkIn(PLACE, key, 37.5827, 126.9831, 18.4)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.schemaVersion").value("1.3"))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        placeLookup.fail(true);
        checkIn(PLACE, UUID.randomUUID().toString(), 37.5826, 126.9831, 18.4)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    void limitsSuccessfulCheckInsToThirtyPerKoreaDay() throws Exception {
        for (int index = 0; index < 31; index++) {
            var placeId = "p-limit-" + index;
            placeLookup.put(placeId, "kr-11-jongno", 10);
            var action = checkIn(placeId, UUID.randomUUID().toString(), 37.5, 127.0, 10);
            if (index < 30) {
                action.andExpect(status().isCreated());
            } else {
                action.andExpect(status().isTooManyRequests())
                        .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                        .andExpect(jsonPath("$.code").value("CHECK_IN_RATE_LIMITED"))
                        .andExpect(jsonPath("$.details.retryAfterSeconds").isNumber());
            }
        }
    }

    private org.springframework.test.web.servlet.ResultActions checkIn(
            String placeId, String key, double latitude, double longitude, double accuracy) throws Exception {
        var request = post("/api/v1/places/{placeId}/check-ins", placeId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(latitude, longitude, accuracy))
                .cookie(
                        new jakarta.servlet.http.Cookie("__Host-onmaru-session", SESSION),
                        new jakarta.servlet.http.Cookie("__Host-onmaru-csrf", "csrf-token"))
                .header("X-CSRF-TOKEN", "csrf-token");
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request);
    }

    private String body(double latitude, double longitude, double accuracy) {
        return "{\"latitude\":" + latitude + ",\"longitude\":" + longitude
                + ",\"accuracyMeters\":" + accuracy + "}";
    }

    @TestConfiguration
    static class TestStampConfiguration {
        @Bean
        @Primary
        TestStampPlaceLookup testStampPlaceLookup() {
            return new TestStampPlaceLookup();
        }
    }

    static final class TestStampPlaceLookup implements CheckInPlaceLookup {
        private final Map<String, VerifiedPlace> places = new HashMap<>();
        private boolean fail;

        void put(String publicId, String regionCode, int distanceMeters) {
            places.put(publicId, new VerifiedPlace(
                    UUID.nameUUIDFromBytes(publicId.getBytes(StandardCharsets.UTF_8)),
                    publicId, regionCode, distanceMeters));
        }

        void fail(boolean value) {
            fail = value;
        }

        void clear() {
            places.clear();
            fail = false;
        }

        @Override
        public Optional<VerifiedPlace> verify(String placeId, double latitude, double longitude) {
            if (fail) {
                throw new IllegalStateException("temporary catalog failure");
            }
            return Optional.ofNullable(places.get(placeId));
        }
    }
}
