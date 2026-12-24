package com.example.ara.service;

import com.example.ara.model.Assessment;
import com.example.ara.model.Assessment.*;
import com.example.ara.model.ScopeResult;
import com.example.ara.model.ScopeResult.ScopeItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Regression tests for the findings of the exhaustive validation (thesis, Section 6.6). */
class ScopeEvaluationServiceTest {

    private final ScopeEvaluationService service = new ScopeEvaluationService();

    private Assessment asset(AssetType type, CriticalityLevel criticality, NetworkExposure exposure) {
        Assessment a = new Assessment();
        a.setAssetName("Test asset");
        a.setAssetType(type);
        a.setCriticality(criticality);
        a.setBusinessImpact(BusinessImpact.HIGH);
        a.setNetworkExposure(exposure);
        a.setAvailabilityRequirement(AvailabilityRequirement.BUSINESS_HOURS);
        a.setCustomDeveloped(Answer.NO);
        a.setThirdPartyIntegrations(Answer.NO);
        a.setRecentChanges(Answer.NO);
        a.setExistingSecurityControls(Answer.YES);
        return a;
    }

    private Optional<ScopeItem> find(ScopeResult result, String area) {
        return result.getScopeItems().stream().filter(i -> i.getTestArea().startsWith(area)).findFirst();
    }

    @Test
    void everyInternetReachableAssetGetsAMandatoryExternalTest() { // F1
        for (NetworkExposure exposure : NetworkExposure.values()) {
            for (AssetType type : AssetType.values()) {
                for (CriticalityLevel criticality : CriticalityLevel.values()) {
                    ScopeResult r = service.evaluate(asset(type, criticality, exposure));
                    boolean reachable = exposure == NetworkExposure.INTERNET_FACING || exposure == NetworkExposure.HYBRID;
                    assertEquals(reachable, find(r, "External Penetration Testing").isPresent());
                    find(r, "External Penetration Testing").ifPresent(i -> assertTrue(i.isMandatory()));
                }
            }
        }
    }

    @Test
    void unknownIsEvaluatedAsTheLessFavourableCase() { // F3
        Assessment a = asset(AssetType.WEB_APPLICATION, CriticalityLevel.HIGH, NetworkExposure.INTERNET_FACING);
        a.setCustomDeveloped(Answer.UNKNOWN);
        a.setThirdPartyIntegrations(Answer.UNKNOWN);
        a.setRecentChanges(Answer.UNKNOWN);
        a.setExistingSecurityControls(Answer.UNKNOWN);
        ScopeResult r = service.evaluate(a);
        assertTrue(find(r, "Secure Code Review").isPresent());
        assertTrue(find(r, "Change-Driven").isPresent());
        assertTrue(find(r, "Third-Party / Supply").isPresent());
        assertEquals(75, r.getRiskScore());
    }

    @Test
    void scoreEqualsTheSumOfItsFactors() { // F8
        Assessment a = asset(AssetType.WEB_APPLICATION, CriticalityLevel.HIGH, NetworkExposure.INTERNET_FACING);
        a.setDataTypes(List.of(DataClassification.PII));
        ScopeResult r = service.evaluate(a);
        assertEquals(70, r.getRiskScore());
        assertEquals("HIGH", r.getRiskRating());
        assertEquals(r.getRiskScore(), r.getScoreFactors().stream().mapToInt(ScopeResult.ScoreFactor::getPoints).sum());
    }

    @Test
    void everyTestAreaNamesTools() {
        for (AssetType type : AssetType.values()) {
            service.evaluate(asset(type, CriticalityLevel.CRITICAL, NetworkExposure.HYBRID)).getScopeItems()
                    .forEach(i -> assertFalse(i.getTools() == null || i.getTools().isBlank(), i.getTestArea()));
        }
    }

    @Test
    void databaseReviewIsNotProposedForPeopleOrPhysicalAssets() { // F6
        for (AssetType type : List.of(AssetType.PERSONNEL, AssetType.PHYSICAL_ASSET)) {
            Assessment a = asset(type, CriticalityLevel.HIGH, NetworkExposure.AIR_GAPPED);
            a.setDataTypes(List.of(DataClassification.CREDENTIALS));
            assertTrue(find(service.evaluate(a), "Database Security Review").isEmpty());
        }
    }

    @Test
    void infrastructureReviewIsMandatoryFromHighCriticality() { // F7
        assertTrue(find(service.evaluate(asset(AssetType.IT_SYSTEM, CriticalityLevel.HIGH, NetworkExposure.INTRANET_ONLY)), "Infrastructure").orElseThrow().isMandatory());
        assertFalse(find(service.evaluate(asset(AssetType.IT_SYSTEM, CriticalityLevel.MEDIUM, NetworkExposure.INTRANET_ONLY)), "Infrastructure").orElseThrow().isMandatory());
    }
}
