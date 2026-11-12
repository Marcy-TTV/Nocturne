package fr.marcy.nocturne.game;
import java.util.UUID;
public record ActionToken(UUID sessionId, long revision) {}
