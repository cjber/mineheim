package dev.cjber.mineheimwilds.raid;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cjber.mineheimwilds.MineheimWilds;
import dev.cjber.mineheimwilds.Tier;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * What the raid of one tier is like, read from {@code data/mineheim_wilds/raid/<tier>.json}. The
 * bearer comes first in every wave and carries the banner.
 */
record RaidKind(
    Component name,
    Component warning,
    BossBarColor bar,
    Item banner,
    EntityType<?> bearer,
    List<Wave> waves) {
  private static final Logger LOGGER = LogUtils.getLogger();

  private static final Codec<RaidKind> CODEC =
      RecordCodecBuilder.create(instance ->
          instance
              .group(
                  ComponentSerialization.CODEC.fieldOf("name").forGetter(RaidKind::name),
                  ComponentSerialization.CODEC.fieldOf("warning").forGetter(RaidKind::warning),
                  BossBarColor.CODEC.fieldOf("bar").forGetter(RaidKind::bar),
                  BuiltInRegistries.ITEM
                      .byNameCodec()
                      .fieldOf("banner")
                      .forGetter(RaidKind::banner),
                  BuiltInRegistries.ENTITY_TYPE
                      .byNameCodec()
                      .fieldOf("bearer")
                      .forGetter(RaidKind::bearer),
                  ExtraCodecs.nonEmptyList(Wave.CODEC.listOf())
                      .fieldOf("waves")
                      .forGetter(RaidKind::waves))
              .apply(instance, RaidKind::new));

  private static final Map<Tier, RaidKind> KINDS = new EnumMap<>(Tier.class);

  static @Nullable RaidKind of(Tier tier) {
    return KINDS.get(tier);
  }

  static void register() {
    ResourceLoader.get(PackType.SERVER_DATA)
        .registerReloadListener(MineheimWilds.id("raids"), new Loader());
  }

  /** How many come for one player at home, and who they are drawn from. */
  record Wave(int size, List<Member> members) {
    private static final Codec<Wave> CODEC =
        RecordCodecBuilder.create(instance ->
            instance
                .group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("size").forGetter(Wave::size),
                    Member.CODEC.listOf().fieldOf("mobs").forGetter(Wave::members))
                .apply(instance, Wave::new));

    /** Mobs of a mod that is not installed leave their share to the others. */
    EntityType<?> pick(RandomSource random, EntityType<?> otherwise) {
      List<Member> known = members.stream().filter(Member::known).toList();
      int roll = random.nextInt(Math.max(1, known.stream().mapToInt(Member::weight).sum()));
      for (Member member : known) {
        roll -= member.weight();
        if (roll < 0) {
          return BuiltInRegistries.ENTITY_TYPE.getValue(member.type());
        }
      }
      return otherwise;
    }
  }

  record Member(Identifier type, int weight) {
    private static final Codec<Member> CODEC =
        RecordCodecBuilder.create(instance ->
            instance
                .group(
                    Identifier.CODEC.fieldOf("type").forGetter(Member::type),
                    ExtraCodecs.POSITIVE_INT.fieldOf("weight").forGetter(Member::weight))
                .apply(instance, Member::new));

    boolean known() {
      return BuiltInRegistries.ENTITY_TYPE.containsKey(type);
    }
  }

  private static final class Loader extends SimpleJsonResourceReloadListener<RaidKind> {
    Loader() {
      super(CODEC, FileToIdConverter.json("raid"));
    }

    @Override
    protected void apply(
        Map<Identifier, RaidKind> read, ResourceManager manager, ProfilerFiller profiler) {
      KINDS.clear();
      for (Tier tier : Tier.values()) {
        RaidKind kind = read.get(MineheimWilds.id(tier.getSerializedName()));
        if (kind != null) {
          KINDS.put(tier, kind);
          kind.waves().stream()
              .flatMap(wave -> wave.members().stream())
              .filter(member -> !member.known())
              .map(Member::type)
              .distinct()
              .forEach(
                  type -> LOGGER.info("No {} in the {} raid: it is not installed", type, tier));
        }
      }
    }
  }
}
