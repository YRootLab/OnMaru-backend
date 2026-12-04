package com.yrootlab.onmaru.journey.exploration;

import java.util.*;

/** AI-reported attribution after BE structural checks, never independent semantic/source certification. */
public record GroundingDetails(Map<String,Place> places,List<Claim> summaryClaims,
        VerificationScope verificationScope,ConditionStatus unverifiedConditionsStatus,List<String> unverifiedConditions) {
    public enum VerificationScope { STRUCTURAL_ONLY }
    public enum ConditionStatus { NOT_REPORTED, REPORTED }
    public enum SupportType { CANONICAL_VALUE, HISTORICAL_FACT, VERIFIED_RELATION, CONDITIONAL_PREFERENCE, INTERPRETATION }
    public enum Tier { A,B,C }
    public GroundingDetails {
        places=places==null?Map.of():Map.copyOf(places);summaryClaims=summaryClaims==null?List.of():List.copyOf(summaryClaims);
        verificationScope=VerificationScope.STRUCTURAL_ONLY;
        unverifiedConditionsStatus=unverifiedConditionsStatus==null?ConditionStatus.NOT_REPORTED:unverifiedConditionsStatus;
        unverifiedConditions=unverifiedConditions==null?List.of():List.copyOf(unverifiedConditions);
        if(places.size()>5 || summaryClaims.size()>12 || unverifiedConditions.size()>20)throw new IllegalArgumentException("invalid grounding metadata");
        if(unverifiedConditions.stream().anyMatch(v->v==null||v.isBlank()||v.length()>200))throw new IllegalArgumentException("invalid condition");
        if(unverifiedConditionsStatus==ConditionStatus.NOT_REPORTED && !unverifiedConditions.isEmpty())throw new IllegalArgumentException("unreported conditions must be empty");
        for(var entry:places.entrySet()) {
            identifier(entry.getKey());
            if(entry.getValue().claims().stream().flatMap(c->c.reportedSources().stream()).anyMatch(source->!entry.getKey().equals(source.placeId())))throw new IllegalArgumentException("grounding place mismatch");
        }
        var allowedPlaces=places.keySet();
        if(summaryClaims.stream().flatMap(c->c.reportedSources().stream()).anyMatch(source->!allowedPlaces.contains(source.placeId())))throw new IllegalArgumentException("summary place mismatch");
        long claims=summaryClaims.size()+places.values().stream().mapToLong(p->p.claims().size()).sum();
        long length=summaryClaims.stream().mapToLong(c->c.text().length()).sum()+places.values().stream().flatMap(p->p.claims().stream()).mapToLong(c->c.text().length()).sum();
        long unique=java.util.stream.Stream.concat(summaryClaims.stream(),places.values().stream().flatMap(p->p.claims().stream())).map(Claim::claimId).distinct().count();
        if(unique!=claims||claims>24||length>6000)throw new IllegalArgumentException("grounding limit exceeded");
    }
    public static GroundingDetails notReported(){return new GroundingDetails(Map.of(),List.of(),VerificationScope.STRUCTURAL_ONLY,ConditionStatus.NOT_REPORTED,List.of());}
    public GroundingDetails visibleTo(Set<String> visible) {
        var filtered=new LinkedHashMap<String,Place>();places.forEach((id,place)->{if(visible.contains(id))filtered.put(id,place);});
        return new GroundingDetails(filtered,summaryClaims.stream().filter(c->c.reportedSources().stream().allMatch(s->visible.contains(s.placeId()))).toList(),verificationScope,unverifiedConditionsStatus,List.of());
    }
    public record Place(List<Claim> claims) {
        public Place {claims=List.copyOf(claims);if(claims.isEmpty()||claims.size()>12)throw new IllegalArgumentException("invalid claim count");}
    }
    public record Claim(String claimId,String kind,String text,Tier tier,SupportType supportType,List<ReportedSource> reportedSources) {
        public Claim(String claimId,String kind,String text,Tier tier,List<ReportedSource> reportedSources) { this(claimId,kind,text,tier,null,reportedSources); }
        public Claim {identifier(claimId);if(kind==null||kind.isBlank()||kind.length()>64||text==null||text.isBlank()||text.length()>1000)throw new IllegalArgumentException("invalid claim");reportedSources=List.copyOf(reportedSources);if(reportedSources.isEmpty()||reportedSources.size()>3)throw new IllegalArgumentException("invalid evidence count");
            if(reportedSources.stream().map(ReportedSource::evidenceId).distinct().count()!=reportedSources.size())throw new IllegalArgumentException("duplicate evidence");
            for(var source:reportedSources) {
                if(tier!=null && (source.tier()==null || tier.ordinal()>source.tier().ordinal()))throw new IllegalArgumentException("tier exceeds reference");
                if((tier!=null||source.tier()!=null)&&!Set.of("FACT","INTERPRETATION","PREFERENCE","CONNECTOR").contains(kind))throw new IllegalArgumentException("invalid tiered claim kind");
                if((tier==Tier.A||source.tier()==Tier.A)&&!"FACT".equals(kind))throw new IllegalArgumentException("tier A requires FACT");
            }
}
    }
    public record ReportedSource(String evidenceId,String placeId,String sourceId,String sourceRevision,Tier tier) {
        public ReportedSource {identifier(evidenceId);identifier(placeId);if(sourceId!=null)identifier(sourceId);if(sourceRevision!=null)identifier(sourceRevision);}
    }
    private static void identifier(String value){if(value==null||!value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}"))throw new IllegalArgumentException("invalid grounding identifier");}
}
