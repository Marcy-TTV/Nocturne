package fr.marcy.nocturne.game;
import java.util.Map;
import java.util.UUID;
/** recipient null denotes a public event; non-null events must remain private. */
public record GameEvent(String key, UUID recipient, Map<String,String> values) {
    public GameEvent { values = Map.copyOf(values); }
}
