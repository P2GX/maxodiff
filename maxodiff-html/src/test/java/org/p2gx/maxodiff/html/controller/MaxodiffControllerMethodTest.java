package org.p2gx.maxodiff.html.controller;

import org.junit.jupiter.api.Test;
import org.p2gx.maxodiff.core.analysis.ScoringMethod;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.html.config.AnalysisGate;
import org.p2gx.maxodiff.html.session.UserSessionData;
import org.springframework.http.HttpStatus;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.ModelAndView;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class MaxodiffControllerMethodTest {

    /** A controller without reference data: both requests are answered before it is needed. */
    private static Object run(AnalysisGate gate, boolean outputJson) throws Exception {
        UserSessionData session = new UserSessionData();
        session.setPpkt(new PhenopacketData("patient", List.of(), List.of(), List.of(), List.of(), false));
        MaxodiffController controller = new MaxodiffController(session, null, null, gate, null);
        return controller.showResults(20, 80, outputJson, ScoringMethod.RANK_CHANGE, false, false,
                new ExtendedModelMap());
    }

    @Test
    void rawDataIsNotYetAvailableForTheMeanRankChange() throws Exception {
        var page = assertInstanceOf(ModelAndView.class, run(new AnalysisGate(1, Duration.ZERO), true));

        assertEquals(HttpStatus.BAD_REQUEST, page.getStatus());
    }

    @Test
    void theMeanRankChangeAlsoWaitsForAFreeSlot() throws Exception {
        AnalysisGate gate = new AnalysisGate(1, Duration.ZERO);
        gate.enter();

        var page = assertInstanceOf(ModelAndView.class, run(gate, false));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, page.getStatus());
    }
}