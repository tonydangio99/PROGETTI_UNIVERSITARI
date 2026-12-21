package it.unina.picus.reporting.domain;

import java.util.List;

/** Thrown by {@link QuarterlyReport#submit} when a rule is not met; nothing has changed (ADR-025). */
public class InvalidReportException extends RuntimeException {

    private final List<FieldProblem> problems;

    public InvalidReportException(List<FieldProblem> problems) {
        super("La scheda contiene " + problems.size() + " campi da correggere");
        this.problems = List.copyOf(problems);
    }

    public List<FieldProblem> getProblems() {
        return problems;
    }
}
