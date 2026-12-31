package org.p2gx.maxodiff.core.io;

/** Which releases of the data an analysis was run with. */
public record DataVersions(String hpo, String hpoa, String annotations) {
}