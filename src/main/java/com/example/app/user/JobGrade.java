package com.example.app.user;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 직급 (job grade) of an employee, from lowest to highest.
 *
 * <p>{@link User} stores the code (e.g. "MANAGER") in a plain VARCHAR column without a
 * CHECK constraint, so adding a grade here later needs no schema change, and the list can
 * move to a code table later. Keep existing codes unchanged, because rows refer to them.
 * {@link #rank()} gives the order for sorting and display.
 */
public enum JobGrade {
    INTERN("인턴"),
    STAFF("사원"),
    SENIOR_STAFF("주임"),
    ASSISTANT_MANAGER("대리"),
    MANAGER("과장"),
    DEPUTY_GENERAL_MANAGER("차장"),
    GENERAL_MANAGER("부장"),
    DIRECTOR("이사"),
    EXECUTIVE("임원"),
    CEO("대표");

    private final String label;

    JobGrade(String label) {
        this.label = label;
    }

    /** Korean name shown on screen, e.g. "과장". */
    public String label() {
        return label;
    }

    /** 1 for the lowest grade, increasing upward. */
    public int rank() {
        return ordinal() + 1;
    }

    /** Finds a grade by its code ("MANAGER"); empty for null or an unknown code. */
    public static Optional<JobGrade> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(g -> g.name().equals(code)).findFirst();
    }

    /** One row of GET /users/grades. */
    public record Option(String code, String label, int rank) {
    }

    public static List<Option> options() {
        return Arrays.stream(values()).map(g -> new Option(g.name(), g.label, g.rank())).toList();
    }
}
