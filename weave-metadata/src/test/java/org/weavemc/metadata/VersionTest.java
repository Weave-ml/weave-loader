package org.weavemc.metadata;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionTest {
    private static void newer(String newer, String older) {
        assertTrue(Version.parse(newer).compareTo(Version.parse(older)) > 0,
                newer + " should be newer than " + older);
    }

    private static void same(String left, String right) {
        assertTrue(Version.parse(left).compareTo(Version.parse(right)) == 0,
                left + " should equal " + right);
    }

    @Test
    void ordersNumericSegmentsNumerically() {
        newer("1.21.10", "1.21.9");
        newer("21.1.268", "21.1.99");
        newer("0.16.15", "0.16.14");
        same("1.0", "1.0.0");
        same("0.116.19+1.21.1", "0.116.19");
    }

    @Test
    void prereleaseSortsBeforeRelease() {
        newer("1.0.0", "1.0.0-beta.2");
        newer("1.0.0-beta.2", "1.0.0-beta.1");
        newer("1.0.0-rc1", "1.0.0-beta.9");
        newer("1.21.1", "1.21.1-pre1");
    }

    @Test
    void fabricRanges() {
        assertTrue(VersionRange.parse(">=1.0.0 <2.0.0").test("1.5.0"));
        assertFalse(VersionRange.parse(">=1.0.0 <2.0.0").test("2.0.0"));
        assertTrue(VersionRange.parse("*").test("anything"));
        assertTrue(VersionRange.parse("").test("0.1"));
        assertTrue(VersionRange.parse("~1.2.3").test("1.2.9"));
        assertFalse(VersionRange.parse("~1.2.3").test("1.3.0"));
        assertTrue(VersionRange.parse("^1.2.3").test("1.9.0"));
        assertFalse(VersionRange.parse("^1.2.3").test("2.0.0"));
        assertTrue(VersionRange.parse("^0.2.3").test("0.2.9"));
        assertFalse(VersionRange.parse("^0.2.3").test("0.3.0"));
        assertTrue(VersionRange.parse("1.20.x").test("1.20.4"));
        assertFalse(VersionRange.parse("1.20.x").test("1.21"));
        assertTrue(VersionRange.parse(">=2.0.0 || <1.0.0").test("0.9.0"));
        assertTrue(VersionRange.parse(">=2.0.0 || <1.0.0").test("2.1.0"));
        assertFalse(VersionRange.parse(">=2.0.0 || <1.0.0").test("1.5.0"));
    }

    @Test
    void mavenRanges() {
        assertTrue(VersionRange.parse("[1.0,2.0)").test("1.9.9"));
        assertFalse(VersionRange.parse("[1.0,2.0)").test("2.0.0"));
        assertTrue(VersionRange.parse("(,1.0]").test("0.9"));
        assertFalse(VersionRange.parse("(,1.0]").test("1.0.1"));
        assertTrue(VersionRange.parse("[1.0]").test("1.0.0"));
        assertFalse(VersionRange.parse("[1.0]").test("1.0.1"));
        assertTrue(VersionRange.parse("[21.1,22)").test("21.1.268"));
        assertTrue(VersionRange.parse("21.1.268").test("21.1.268"));
        assertFalse(VersionRange.parse("21.1.268").test("21.1.267"));
    }
}
