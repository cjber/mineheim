package dev.cjber.noportalore;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tells the first blocked tick of a portal entry from the ticks that follow it.
 *
 * <p>A portal block asks an entity whether it can use the portal on every tick it overlaps the
 * block. A blocked entity never gets a portal process, so there is no vanilla state that says it is
 * still inside. Consecutive ticks belong to the same entry; a gap means the entity left and came
 * back.
 */
public final class EntryTracker {
  private final Map<UUID, Long> lastBlockedTick = new HashMap<>();

  /** Records a blocked tick and returns true when it starts a new portal entry. */
  public boolean firstBlockedTick(UUID id, long gameTime) {
    Long last = lastBlockedTick.put(id, gameTime);
    return last == null || gameTime - last > 1;
  }

  public void forget(UUID id) {
    lastBlockedTick.remove(id);
  }
}
