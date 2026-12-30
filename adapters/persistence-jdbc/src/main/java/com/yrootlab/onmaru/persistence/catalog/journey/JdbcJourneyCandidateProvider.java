package com.yrootlab.onmaru.persistence.catalog.journey;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yrootlab.onmaru.journey.worker.CandidatePayload;
import com.yrootlab.onmaru.journey.worker.JourneyCandidate;
import com.yrootlab.onmaru.journey.worker.JourneyCandidateProvider;
import com.yrootlab.onmaru.journey.worker.JourneyWorkerRequest;
import com.yrootlab.onmaru.journey.worker.plan.JourneyPlanExecutionPorts.ExplorationContextReader;
import com.yrootlab.onmaru.persistence.journey.exploration.JdbcExplorationContextReader;

import javax.sql.DataSource;
import java.util.List;
import java.util.Objects;

/** Supplies the journey candidate set from the active catalog revision, scoped to the request's region. */
public final class JdbcJourneyCandidateProvider implements JourneyCandidateProvider {

    /** AI proposal input bound (candidateCount <= 12). */
    static final int MAX_CANDIDATES = 12;

    private final DataSource dataSource;
    private final ExplorationContextReader contextReader;

    public JdbcJourneyCandidateProvider(DataSource dataSource) {
        this(dataSource, new JdbcExplorationContextReader(dataSource, new ObjectMapper()));
    }

    public JdbcJourneyCandidateProvider(DataSource dataSource, ExplorationContextReader contextReader) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
        this.contextReader = Objects.requireNonNull(contextReader, "contextReader must not be null");
    }

    @Override
    public CandidatePayload retrieve(JourneyWorkerRequest request) {
        List<String> excludedPlaceIds = request.explorationId() != null
                ? contextReader.read(request.explorationId()).excludedPlaceIds()
                : List.of();
        String query = Objects.toString(request.queryText(), "").replaceAll("\\s+", "");
        boolean hanok = query.contains("한옥");
        String category = query.contains("한옥카페") ? "HANOK_CAFE"
                : query.contains("한옥숙소") || query.contains("한옥스테이") ? "HANOK_STAY"
                : query.contains("한옥체험") ? "HANOK_EXPERIENCE" : null;
        boolean village = query.contains("한옥마을");
        boolean walk = hanok && category == null && (village || query.contains("산책")
                || query.contains("걷기") || query.contains("걷고"));
        var places = ApprovedPlaceReader.read(
                dataSource, request.regionCode(), category, null, excludedPlaceIds, MAX_CANDIDATES,
                hanok, walk, village);
        List<JourneyCandidate> candidates = places.stream()
                .map(place -> new JourneyCandidate(place.placeId()))
                .toList();
        return new CandidatePayload(request.datasetRevision(), candidates);
    }
}
