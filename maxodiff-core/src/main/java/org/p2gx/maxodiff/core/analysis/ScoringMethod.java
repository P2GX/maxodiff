package org.p2gx.maxodiff.core.analysis;

/** How the diagnostic tests are scored. */
public enum ScoringMethod {
    /** How many places the diseases are expected to move; the default. */
    RANK_CHANGE,
    /** The simulation based maxodiff score. */
    MAXODIFF
}