package com.mukuyujuniorschool.independent;

import java.util.List;
import java.util.Locale;

/** Pure calculations. Verified Mukuyu grading bands; missing marks excluded. */
public final class Calc {
    private Calc() {}

    public static String grade(double score) {
        if (score >= 90) return "EE1";
        if (score >= 75) return "EE2";
        if (score >= 58) return "ME1";
        if (score >= 41) return "ME2";
        if (score >= 31) return "AE1";
        if (score >= 21) return "AE2";
        if (score >= 11) return "BE1";
        return "BE2";
    }

    public static String gradeLabel(String g) {
        switch (g) {
            case "EE1": case "EE2": return "Exceeding Expectations";
            case "ME1": case "ME2": return "Meeting Expectations";
            case "AE1": case "AE2": return "Approaching Expectations";
            default: return "Below Expectations";
        }
    }

    /** Mean of present scores only. NaN when none (missing never counts as 0). */
    public static double mean(List<Double> scores) {
        if (scores == null || scores.isEmpty()) return Double.NaN;
        double s = 0; int n = 0;
        for (Double d : scores) if (d != null && !d.isNaN()) { s += d; n++; }
        return n == 0 ? Double.NaN : s / n;
    }

    public static double total(List<Double> scores) {
        double s = 0;
        if (scores != null) for (Double d : scores) if (d != null && !d.isNaN()) s += d;
        return s;
    }

    public static String fmt(double v) {
        if (Double.isNaN(v)) return "—";
        return String.format(Locale.US, "%.1f", v);
    }

    /** Competition ranking ("1224"): position of value among totals, 1 = highest. */
    public static int position(double value, List<Double> totals) {
        int pos = 1;
        if (totals != null) for (Double t : totals) if (t != null && t > value) pos++;
        return pos;
    }

    /** Compare dotted versions: negative if a<b, 0 equal, positive if a>b. */
    public static int compareVersions(String a, String b) {
        String[] pa = clean(a).split("\\."), pb = clean(b).split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? num(pa[i]) : 0;
            int y = i < pb.length ? num(pb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }
    private static String clean(String v) {
        if (v == null) return "0";
        return v.trim().replaceFirst("^[vV]", "").split("[-+ ]")[0];
    }
    private static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); }
        catch (Exception e) { return 0; }
    }
}
