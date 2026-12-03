package fr.marcy.nocturne.simulation.report;

import fr.marcy.nocturne.simulation.engine.BotPolicy.Version;
import fr.marcy.nocturne.simulation.preset.SimulationPreset;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** A finished attempt including the exact inputs needed to replay it. */
public record SimulationReport(UUID id, SimulationPreset preset, String scenarioId, long seed,
                               Status status, Instant startedAt, Instant finishedAt, String outcome,
                               Map<String, String> configuration, List<String> actions,
                               List<String> assertions, List<String> errors, Version botPolicyVersion) {
    public enum Status { PASSED, FAILED, INTERRUPTED, NOT_RUN }

    public SimulationReport(UUID id, SimulationPreset preset, String scenarioId, long seed,
                            Status status, Instant startedAt, Instant finishedAt, String outcome,
                            Map<String, String> configuration, List<String> actions,
                            List<String> assertions, List<String> errors) {
        this(id, preset, scenarioId, seed, status, startedAt, finishedAt, outcome,
                configuration, actions, assertions, errors, Version.CURRENT);
    }

    public SimulationReport {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(preset, "preset");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(finishedAt, "finishedAt");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(botPolicyVersion, "botPolicyVersion");
        configuration = Collections.unmodifiableMap(new LinkedHashMap<>(configuration));
        actions = List.copyOf(actions);
        assertions = List.copyOf(assertions);
        errors = List.copyOf(errors);
    }
}
