package org.p2gx.maxodiff.html.controller;

import org.junit.jupiter.api.Test;
import org.p2gx.maxodiff.core.model.PhenopacketData;
import org.p2gx.maxodiff.html.session.UserSessionData;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MaxodiffControllerNewAnalysisTest {

    @Test
    void newAnalysisForgetsThePatient() {
        var session = new UserSessionData();
        session.setPpkt(new PhenopacketData("patient", List.of(), List.of(), List.of(), List.of(), false));
        var controller = new MaxodiffController(session, null, null, null, null);
        assertEquals("redirect:/maxodiff", controller.newAnalysis());
        assertNull(session.getPpkt());
    }
}