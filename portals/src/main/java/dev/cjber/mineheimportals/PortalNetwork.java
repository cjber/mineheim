package dev.cjber.mineheimportals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Who links with whom. The server overworld owns the only copy. */
public final class PortalNetwork extends SavedData {
  public static final int MAX_NAME_LENGTH = 16;

  public enum Status {
    LINKED,
    ALREADY_LINKED,
    UNPAIRED
  }

  public record Key(GlobalPos pos, Direction facing) {
    public static final Codec<Key> CODEC =
        RecordCodecBuilder.create(instance ->
            instance
                .group(
                    GlobalPos.CODEC.fieldOf("pos").forGetter(Key::pos),
                    Direction.CODEC.fieldOf("facing").forGetter(Key::facing))
                .apply(instance, Key::new));

    public Key {
      if (!facing.getAxis().isHorizontal()) {
        throw new IllegalArgumentException("a portal faces horizontally");
      }
    }
  }

  private static final class Entry {
    private final Key key;
    private String name;
    private final long order;
    private @Nullable Key partner;

    private Entry(Key key, String name, long order, Optional<Key> partner) {
      this(key, name, order);
      this.partner = partner.orElse(null);
    }

    private Entry(Key key, String name, long order) {
      this.key = key;
      this.name = name;
      this.order = order;
    }

    private static final Codec<Entry> CODEC =
        RecordCodecBuilder.create(instance ->
            instance
                .group(
                    Key.CODEC.fieldOf("key").forGetter(entry -> entry.key),
                    Codec.STRING.optionalFieldOf("name", "").forGetter(entry -> entry.name),
                    Codec.LONG.fieldOf("order").forGetter(entry -> entry.order),
                    Key.CODEC
                        .optionalFieldOf("partner")
                        .forGetter(entry -> Optional.ofNullable(entry.partner)))
                .apply(instance, Entry::new));
  }

  public static final Codec<PortalNetwork> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  Entry.CODEC
                      .listOf()
                      .optionalFieldOf("portals", List.of())
                      .forGetter(network -> List.copyOf(network.entries.values())),
                  Codec.LONG
                      .optionalFieldOf("next_order", 0L)
                      .forGetter(network -> network.nextOrder))
              .apply(instance, PortalNetwork::new));

  public static final SavedDataType<PortalNetwork> TYPE =
      new SavedDataType<>(
          Identifier.fromNamespaceAndPath(MineheimPortals.MOD_ID, "portals"),
          PortalNetwork::new,
          CODEC,
          DataFixTypes.SAVED_DATA_MAP_INDEX);

  private final Map<Key, Entry> entries = new LinkedHashMap<>();
  private long nextOrder;

  public PortalNetwork() {}

  private PortalNetwork(List<Entry> portals, long nextOrder) {
    long highest = nextOrder;
    for (Entry entry : portals) {
      entries.put(entry.key, entry);
      highest = Math.max(highest, entry.order + 1);
    }
    this.nextOrder = highest;
    repairLinks();
  }

  public static PortalNetwork get(ServerLevel level) {
    return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
  }

  public static String cleanName(@Nullable String raw) {
    if (raw == null) {
      return "";
    }
    String name = StringUtil.filterText(raw).trim();
    if (name.length() > MAX_NAME_LENGTH) {
      name = name.substring(0, MAX_NAME_LENGTH);
    }
    return name.trim();
  }

  private static String nameKey(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  public boolean contains(Key key) {
    return entries.containsKey(key);
  }

  public @Nullable Key partner(Key key) {
    Entry entry = entries.get(key);
    return entry == null ? null : entry.partner;
  }

  public @Nullable String name(Key key) {
    Entry entry = entries.get(key);
    return entry == null ? null : entry.name;
  }

  public Status add(Key key, String rawName) {
    if (entries.containsKey(key)) {
      return rename(key, rawName);
    }
    String name = cleanName(rawName);
    entries.put(key, new Entry(key, name, nextOrder++));
    reconcileGroup(nameKey(name));
    setDirty();
    return status(key);
  }

  public Status rename(Key key, String rawName) {
    Entry entry = entries.get(key);
    if (entry == null) {
      return add(key, rawName);
    }
    String name = cleanName(rawName);
    String oldKey = nameKey(entry.name);
    String newKey = nameKey(name);
    if (!oldKey.equals(newKey) && entry.partner != null) {
      Entry partner = entries.get(entry.partner);
      if (partner != null && key.equals(partner.partner)) {
        partner.partner = null;
      }
      entry.partner = null;
    }
    entry.name = name;
    reconcileGroup(oldKey);
    if (!oldKey.equals(newKey)) {
      reconcileGroup(newKey);
    }
    setDirty();
    return status(key);
  }

  public boolean remove(Key key) {
    Entry entry = entries.remove(key);
    if (entry == null) {
      return false;
    }
    if (entry.partner != null) {
      Entry partner = entries.get(entry.partner);
      if (partner != null && key.equals(partner.partner)) {
        partner.partner = null;
      }
    }
    reconcileGroup(nameKey(entry.name));
    setDirty();
    return true;
  }

  public void syncLoaded(MinecraftServer server) {
    for (Entry entry : entries.values()) {
      ServerLevel level = server.getLevel(entry.key.pos().dimension());
      if (level == null || !level.isLoaded(entry.key.pos().pos())) {
        continue;
      }
      WoodenPortalBlock.applyLinked(level, entry.key, entry.partner != null);
    }
  }

  private Status status(Key key) {
    Entry entry = entries.get(key);
    if (entry == null) {
      return Status.UNPAIRED;
    }
    if (entry.partner != null) {
      return Status.LINKED;
    }
    String ownKey = nameKey(entry.name);
    for (Entry other : entries.values()) {
      if (!other.key.equals(key) && other.partner != null && nameKey(other.name).equals(ownKey)) {
        return Status.ALREADY_LINKED;
      }
    }
    return Status.UNPAIRED;
  }

  private void repairLinks() {
    List<Key> toClear = new ArrayList<>();
    for (Entry entry : entries.values()) {
      if (entry.partner == null) {
        continue;
      }
      Entry partner = entries.get(entry.partner);
      if (partner == null || !entry.key.equals(partner.partner)) {
        toClear.add(entry.key);
      }
    }
    for (Key key : toClear) {
      Entry entry = entries.get(key);
      if (entry != null) {
        entry.partner = null;
      }
    }
  }

  private void reconcileGroup(String normalizedName) {
    List<Entry> group = new ArrayList<>();
    for (Entry entry : entries.values()) {
      if (nameKey(entry.name).equals(normalizedName)) {
        group.add(entry);
      }
    }
    group.sort(Comparator.comparingLong(entry -> entry.order));

    List<Entry> pair = null;
    for (Entry entry : group) {
      if (entry.partner == null) {
        continue;
      }
      Entry partner = entries.get(entry.partner);
      if (partner != null
          && entry.key.equals(partner.partner)
          && nameKey(partner.name).equals(normalizedName)) {
        pair = List.of(entry, partner);
        break;
      }
    }

    for (Entry entry : group) {
      boolean inPair = pair != null && (entry == pair.get(0) || entry == pair.get(1));
      if (!inPair && entry.partner != null) {
        Entry oldPartner = entries.get(entry.partner);
        if (oldPartner != null && entry.key.equals(oldPartner.partner)) {
          oldPartner.partner = null;
        }
        entry.partner = null;
      }
    }

    if (pair == null && group.size() >= 2) {
      Entry first = group.get(0);
      Entry second = group.get(1);
      first.partner = second.key;
      second.partner = first.key;
    }
  }
}
