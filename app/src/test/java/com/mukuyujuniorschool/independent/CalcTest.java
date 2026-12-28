package com.mukuyujuniorschool.independent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CalcTest {
    @Test public void gradingBands() {
        assertEquals("EE1", Calc.grade(90)); assertEquals("EE1", Calc.grade(100));
        assertEquals("EE2", Calc.grade(75)); assertEquals("EE2", Calc.grade(89.9));
        assertEquals("ME1", Calc.grade(58)); assertEquals("ME2", Calc.grade(41));
        assertEquals("AE1", Calc.grade(31)); assertEquals("AE2", Calc.grade(21));
        assertEquals("BE1", Calc.grade(11)); assertEquals("BE2", Calc.grade(10.9));
        assertEquals("BE2", Calc.grade(0));
    }
    @Test public void missingExcludedNeverZero() {
        assertEquals(80.0, Calc.mean(Arrays.asList(90.0, 70.0)), 0.001);
        assertTrue(Double.isNaN(Calc.mean(Collections.emptyList())));
        assertEquals(160.0, Calc.total(Arrays.asList(90.0, 70.0)), 0.001);
    }
    @Test public void competitionPosition() {
        assertEquals(1, Calc.position(200, Arrays.asList(200.0, 180.0, 200.0)));
        assertEquals(3, Calc.position(180, Arrays.asList(200.0, 180.0, 200.0)));
    }
    @Test public void versionCompare() {
        assertTrue(Calc.compareVersions("v1.0.5", "1.0.4") > 0);
        assertEquals(0, Calc.compareVersions("v1.0.5", "1.0.5"));
        assertTrue(Calc.compareVersions("1.0.4", "1.0.5") < 0);
        assertTrue(Calc.compareVersions("v1.1.0", "1.0.99") > 0);
    }
}
