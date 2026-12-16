package com.example.app.project;

/** Progress of a project. A COMPLETED project is read-only except for its status. */
public enum ProjectStatus {
    PLANNED("예정"),
    IN_PROGRESS("진행 중"),
    ON_HOLD("보류"),
    COMPLETED("완료");

    private final String label;

    ProjectStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
