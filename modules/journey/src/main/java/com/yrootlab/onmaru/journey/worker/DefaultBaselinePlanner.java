package com.yrootlab.onmaru.journey.worker;

public final class DefaultBaselinePlanner implements BaselinePlanner {

    private static final int BOARD_LIMIT = 3;
    private static final java.util.regex.Pattern COUNT =
            java.util.regex.Pattern.compile("(?<![0-9])([1-5])\\s*곳");

    @Override
    public JourneyWorkerPlan plan(CandidatePayload payload) {
        return plan(payload, "");
    }

    @Override
    public JourneyWorkerPlan plan(CandidatePayload payload, String query) {
        var count = COUNT.matcher(query == null ? "" : query);
        boolean explicit = count.find();
        int limit = explicit ? Integer.parseInt(count.group(1)) : BOARD_LIMIT;
        var refs = payload.candidates().stream()
                .map(JourneyCandidate::ref)
                .distinct()
                .limit(limit)
                .toList();
        if (refs.isEmpty()) {
            return new JourneyWorkerPlan(refs, "NO_RESULTS");
        }
        String summary = explicit && refs.size() < limit
                ? "요청한 " + limit + "곳 중 조건에 맞는 후보 " + refs.size() + "곳을 찾았습니다." : null;
        return new JourneyWorkerPlan(refs, "INITIAL_BOARD", java.util.Map.of(), summary);
    }
}
