package dev.cjber.mineheimportals;

import com.mojang.serialization.MapCodec;
import dev.cjber.mineheimportals.network.OpenPortalScreenPayload;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A three by three wooden portal. Only players, or what they ride, go through. */
public final class WoodenPortalBlock extends BaseEntityBlock implements Portal {
  public static final MapCodec<WoodenPortalBlock> CODEC = simpleCodec(WoodenPortalBlock::new);
  public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
  public static final EnumProperty<PortalColumn> COLUMN =
      EnumProperty.create("column", PortalColumn.class);
  public static final IntegerProperty ROW = IntegerProperty.create("row", 0, 2);
  public static final BooleanProperty LINKED = BooleanProperty.create("linked");

  private static final List<Direction> HORIZONTALS =
      List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

  private static final double ARRIVAL_DISTANCE = 1.2;
  private static final SoundEvent TRAVEL_SOUND = SoundEvents.ENDERMAN_TELEPORT;
  private static final float TRAVEL_VOLUME = 0.4F;
  private static final float TRAVEL_PITCH = 1.4F;
  private static final DustParticleOptions MOTE = new DustParticleOptions(0x96F6CE, 0.6F);

  private static final Map<Direction, VoxelShape[]> COLLISION = new EnumMap<>(Direction.class);
  private static final Map<Direction, VoxelShape[]> OUTLINE = new EnumMap<>(Direction.class);
  private static final Map<Direction, VoxelShape[]> TRIGGER = new EnumMap<>(Direction.class);

  static {
    for (Direction facing : HORIZONTALS) {
      COLLISION.put(facing, new VoxelShape[9]);
      OUTLINE.put(facing, new VoxelShape[9]);
      TRIGGER.put(facing, new VoxelShape[9]);
    }
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        VoxelShape collision = northCollision(column, row);
        VoxelShape outline = northOutline(column, row);
        VoxelShape trigger = northTrigger(column, row);
        Map<Direction, VoxelShape> collisions = Shapes.rotateHorizontal(collision);
        Map<Direction, VoxelShape> outlines = Shapes.rotateHorizontal(outline);
        Map<Direction, VoxelShape> triggers = Shapes.rotateHorizontal(trigger);
        for (Direction facing : HORIZONTALS) {
          int index = index(column, row);
          COLLISION.get(facing)[index] = collisions.get(facing);
          OUTLINE.get(facing)[index] = outlines.get(facing);
          TRIGGER.get(facing)[index] = triggers.get(facing);
        }
      }
    }
  }

  public WoodenPortalBlock(BlockBehaviour.Properties properties) {
    super(properties);
    registerDefaultState(
        stateDefinition
            .any()
            .setValue(FACING, Direction.NORTH)
            .setValue(COLUMN, PortalColumn.MIDDLE)
            .setValue(ROW, 0)
            .setValue(LINKED, false));
  }

  private static int index(PortalColumn column, int row) {
    return column.ordinal() * 3 + row;
  }

  private static VoxelShape northCollision(PortalColumn column, int row) {
    if (row == 2) {
      return Block.box(0.0, 6.0, 4.0, 16.0, 16.0, 12.0);
    }
    return switch (column) {
      case LEFT -> Block.box(7.0, 0.0, 4.0, 16.0, 16.0, 12.0);
      case RIGHT -> Block.box(0.0, 0.0, 4.0, 9.0, 16.0, 12.0);
      case MIDDLE -> Shapes.empty();
    };
  }

  private static VoxelShape northOutline(PortalColumn column, int row) {
    return column == PortalColumn.MIDDLE && row < 2
        ? Block.box(0.0, 0.0, 7.0, 16.0, 16.0, 9.0)
        : northCollision(column, row);
  }

  private static VoxelShape northTrigger(PortalColumn column, int row) {
    if (row == 2) {
      return Shapes.empty();
    }
    return switch (column) {
      case LEFT -> Block.box(0.0, 0.0, 6.0, 7.0, 16.0, 10.0);
      case RIGHT -> Block.box(9.0, 0.0, 6.0, 16.0, 16.0, 10.0);
      case MIDDLE -> Block.box(0.0, 0.0, 6.0, 16.0, 16.0, 10.0);
    };
  }

  public static int lightLevel(BlockState state) {
    return state.getValue(COLUMN) == PortalColumn.MIDDLE
            && state.getValue(ROW) == 1
            && state.getValue(LINKED)
        ? 11
        : 0;
  }

  @Override
  protected MapCodec<WoodenPortalBlock> codec() {
    return CODEC;
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING, COLUMN, ROW, LINKED);
  }

  private static Direction columnDirection(Direction facing, PortalColumn column) {
    return switch (column) {
      case LEFT -> facing.getClockWise();
      case MIDDLE -> null;
      case RIGHT -> facing.getCounterClockWise();
    };
  }

  public static BlockPos cell(
      Direction facing, BlockPos bottomMiddle, PortalColumn column, int row) {
    Direction side = columnDirection(facing, column);
    int dx = side == null ? 0 : side.getStepX();
    int dz = side == null ? 0 : side.getStepZ();
    return bottomMiddle.offset(dx, row, dz);
  }

  public static BlockPos bottomMiddle(BlockState state, BlockPos pos) {
    Direction facing = state.getValue(FACING);
    PortalColumn column = state.getValue(COLUMN);
    int row = state.getValue(ROW);
    Direction side = columnDirection(facing, column);
    int dx = side == null ? 0 : side.getStepX();
    int dz = side == null ? 0 : side.getStepZ();
    return pos.offset(-dx, -row, -dz);
  }

  static PortalNetwork.Key key(BlockState state, BlockPos pos, ResourceKey<Level> dimension) {
    return new PortalNetwork.Key(
        GlobalPos.of(dimension, bottomMiddle(state, pos)), state.getValue(FACING));
  }

  private static boolean portalStands(
      LevelReader level, BlockPos bottomMiddle, Direction facing, boolean loadChunks) {
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, bottomMiddle, column, row);
        if (level instanceof Level serverLevel) {
          if (loadChunks) {
            serverLevel.getChunkAt(cell);
          } else if (!serverLevel.isLoaded(cell)) {
            continue;
          }
        }
        BlockState state = level.getBlockState(cell);
        if (!(state.getBlock() instanceof WoodenPortalBlock)
            || state.getValue(FACING) != facing
            || state.getValue(COLUMN) != column
            || state.getValue(ROW) != row) {
          return false;
        }
      }
    }
    return true;
  }

  private static boolean isComplete(LevelReader level, BlockPos pos, BlockState state) {
    return portalStands(level, bottomMiddle(state, pos), state.getValue(FACING), false);
  }

  @Override
  public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
    Level level = context.getLevel();
    BlockPos bottom = context.getClickedPos();
    Direction facing = context.getHorizontalDirection().getOpposite();
    if (bottom.getY() < level.getMinY() || bottom.getY() + 2 > level.getMaxY()) {
      return null;
    }
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, bottom, column, row);
        if (!level.getWorldBorder().isWithinBounds(cell)
            || !level.getBlockState(cell).canBeReplaced(context)) {
          return null;
        }
      }
      BlockPos foot = cell(facing, bottom, column, 0);
      BlockPos ground = foot.below();
      if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)) {
        return null;
      }
    }
    return defaultBlockState()
        .setValue(FACING, facing)
        .setValue(COLUMN, PortalColumn.MIDDLE)
        .setValue(ROW, 0)
        .setValue(LINKED, false);
  }

  /** Sets all nine parts before any neighbour reacts, so none sees a portal half built. */
  public void raise(Level level, BlockPos pos, Direction facing) {
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, pos, column, row);
        level.setBlock(
            cell,
            defaultBlockState()
                .setValue(FACING, facing)
                .setValue(COLUMN, column)
                .setValue(ROW, row)
                .setValue(LINKED, false),
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
      }
    }
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, pos, column, row);
        BlockState placed = level.getBlockState(cell);
        if (placed.is(this)) {
          placed.updateNeighbourShapes(level, cell, Block.UPDATE_ALL);
          level.updateNeighborsAt(cell, this);
        }
      }
    }
  }

  @Override
  public void setPlacedBy(
      Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack itemStack) {
    Direction facing = state.getValue(FACING);
    if (level instanceof ServerLevel server) {
      PortalNetwork network = PortalNetwork.get(server);
      PortalNetwork.Key key = new PortalNetwork.Key(GlobalPos.of(server.dimension(), pos), facing);
      String name =
          server.getBlockEntity(pos) instanceof WoodenPortalBlockEntity entity
              ? entity.getName()
              : "";
      network.add(key, name);
      network.syncLoaded(server.getServer());
      if (by instanceof ServerPlayer player) {
        openNameScreen(player, pos, name);
      }
    }
  }

  private static void clearOtherParts(Level level, BlockPos keep, BlockState state) {
    Direction facing = state.getValue(FACING);
    BlockPos bottom = bottomMiddle(state, keep);
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, bottom, column, row);
        if (cell.equals(keep)) {
          continue;
        }
        BlockState other = level.getBlockState(cell);
        if (other.is(state.getBlock())) {
          level.setBlock(
              cell,
              Blocks.AIR.defaultBlockState(),
              Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
          level.levelEvent(2001, cell, Block.getId(other));
        }
      }
    }
  }

  @Override
  public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
    if (!level.isClientSide() && player.preventsBlockDrops()) {
      clearOtherParts(level, pos, state);
    }
    return super.playerWillDestroy(level, pos, state, player);
  }

  @Override
  protected void affectNeighborsAfterRemoval(
      BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
    PortalNetwork network = PortalNetwork.get(level);
    PortalNetwork.Key key =
        new PortalNetwork.Key(
            GlobalPos.of(level.dimension(), bottomMiddle(state, pos)), state.getValue(FACING));
    if (network.remove(key)) {
      network.syncLoaded(level.getServer());
    }
  }

  @Override
  protected BlockState updateShape(
      BlockState state,
      LevelReader level,
      ScheduledTickAccess ticks,
      BlockPos pos,
      Direction directionToNeighbour,
      BlockPos neighbourPos,
      BlockState neighbourState,
      RandomSource random) {
    if (!isComplete(level, pos, state)) {
      return Blocks.AIR.defaultBlockState();
    }
    return super.updateShape(
        state, level, ticks, pos, directionToNeighbour, neighbourPos, neighbourState, random);
  }

  @Override
  protected BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }

  @Override
  protected BlockState mirror(BlockState state, Mirror mirror) {
    BlockState rotated = state.rotate(mirror.getRotation(state.getValue(FACING)));
    if (mirror == Mirror.NONE) {
      return rotated;
    }
    return switch (rotated.getValue(COLUMN)) {
      case LEFT -> rotated.setValue(COLUMN, PortalColumn.RIGHT);
      case RIGHT -> rotated.setValue(COLUMN, PortalColumn.LEFT);
      case MIDDLE -> rotated;
    };
  }

  @Override
  protected VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return OUTLINE.get(state.getValue(FACING))[index(state.getValue(COLUMN), state.getValue(ROW))];
  }

  @Override
  protected VoxelShape getCollisionShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return COLLISION
        .get(state.getValue(FACING))[index(state.getValue(COLUMN), state.getValue(ROW))];
  }

  @Override
  protected VoxelShape getEntityInsideCollisionShape(
      BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
    return TRIGGER.get(state.getValue(FACING))[index(state.getValue(COLUMN), state.getValue(ROW))];
  }

  @Override
  protected boolean propagatesSkylightDown(BlockState state) {
    return true;
  }

  @Override
  protected boolean useShapeForLightOcclusion(BlockState state) {
    return true;
  }

  @Override
  protected boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }

  @Override
  public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return state.getValue(COLUMN) == PortalColumn.MIDDLE && state.getValue(ROW) == 0
        ? new WoodenPortalBlockEntity(pos, state)
        : null;
  }

  @Override
  public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
      Level level, BlockState state, BlockEntityType<T> type) {
    if (level.isClientSide()) {
      return null;
    }
    return createTickerHelper(
        type, MineheimPortals.WOODEN_PORTAL_ENTITY, WoodenPortalBlockEntity::serverTick);
  }

  @Override
  protected InteractionResult useWithoutItem(
      BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
    if (!(level instanceof ServerLevel server)) {
      return InteractionResult.SUCCESS;
    }
    BlockPos bottom = bottomMiddle(state, pos);
    String name =
        server.getBlockEntity(bottom) instanceof WoodenPortalBlockEntity entity
            ? entity.getName()
            : "";
    if (player instanceof ServerPlayer serverPlayer) {
      openNameScreen(serverPlayer, bottom, name);
    }
    return InteractionResult.SUCCESS;
  }

  static void openNameScreen(ServerPlayer player, BlockPos pos, String name) {
    if (ServerPlayNetworking.canSend(player, OpenPortalScreenPayload.TYPE)) {
      ServerPlayNetworking.send(player, new OpenPortalScreenPayload(pos, name));
    }
  }

  public static void handleSetName(ServerPlayer player, BlockPos pos, String rawName) {
    ServerLevel level = player.level();
    // The position comes from the client: reading an unloaded one would load or generate its chunk.
    if (!level.isLoaded(pos)) {
      return;
    }
    BlockState state = level.getBlockState(pos);
    if (!state.is(MineheimPortals.WOODEN_PORTAL)
        || state.getValue(COLUMN) != PortalColumn.MIDDLE
        || state.getValue(ROW) != 0) {
      return;
    }
    if (!anyPartInReach(player, pos, state.getValue(FACING))
        || !player.mayBuild()
        || player.isSpectator()
        || !level.mayInteract(player, pos)) {
      return;
    }
    if (!(level.getBlockEntity(pos) instanceof WoodenPortalBlockEntity entity)) {
      return;
    }
    String name = PortalNetwork.cleanName(rawName);
    PortalNetwork network = PortalNetwork.get(level);
    PortalNetwork.Key key =
        new PortalNetwork.Key(GlobalPos.of(level.dimension(), pos), state.getValue(FACING));
    PortalNetwork.Status status = network.rename(key, name);
    entity.setName(name);
    network.syncLoaded(level.getServer());
    BlockState current = level.getBlockState(pos);
    level.sendBlockUpdated(pos, current, current, Block.UPDATE_ALL);
    sendFeedback(player, status, name);
  }

  private static boolean anyPartInReach(ServerPlayer player, BlockPos bottom, Direction facing) {
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        if (player.isWithinBlockInteractionRange(cell(facing, bottom, column, row), 1.0)) {
          return true;
        }
      }
    }
    return false;
  }

  private static void sendFeedback(ServerPlayer player, PortalNetwork.Status status, String name) {
    String message =
        "message.mineheim_portals."
            + switch (status) {
              case LINKED -> "linked";
              case ALREADY_LINKED -> "already_linked";
              case UNPAIRED -> "build_another";
            };
    player.sendOverlayMessage(
        name.isEmpty()
            ? Component.translatable(message + "_unnamed")
            : Component.translatable(message, name));
  }

  public static void applyLinked(ServerLevel level, PortalNetwork.Key key, boolean linked) {
    Direction facing = key.facing();
    BlockPos bottom = key.pos().pos();
    for (PortalColumn column : PortalColumn.values()) {
      for (int row = 0; row <= 2; row++) {
        BlockPos cell = cell(facing, bottom, column, row);
        if (!level.isLoaded(cell)) {
          continue;
        }
        BlockState state = level.getBlockState(cell);
        if (!(state.getBlock() instanceof WoodenPortalBlock)
            || state.getValue(FACING) != facing
            || state.getValue(COLUMN) != column
            || state.getValue(ROW) != row
            || state.getValue(LINKED) == linked) {
          continue;
        }
        level.setBlock(cell, state.setValue(LINKED, linked), Block.UPDATE_ALL);
      }
    }
  }

  @Override
  protected void entityInside(
      BlockState state,
      Level level,
      BlockPos pos,
      Entity entity,
      InsideBlockEffectApplier effectApplier,
      boolean isPrecise) {
    if (!entity.canUsePortal(false)) {
      return;
    }
    if (!entity.getSelfAndPassengers().anyMatch(passenger -> passenger instanceof Player)) {
      return;
    }
    if (level instanceof ServerLevel server) {
      PortalNetwork.Key key = key(state, pos, server.dimension());
      if (PortalArrival.hold(entity, server, key)) {
        return;
      }
    }
    entity.setAsInsidePortal(this, pos);
  }

  @Override
  public int getPortalTransitionTime(ServerLevel level, Entity entity) {
    return 0;
  }

  @Override
  public @Nullable TeleportTransition getPortalDestination(
      ServerLevel currentLevel, Entity entity, BlockPos portalEntryPos) {
    BlockState entryState = currentLevel.getBlockState(portalEntryPos);
    if (!(entryState.getBlock() instanceof WoodenPortalBlock)) {
      return null;
    }
    PortalNetwork network = PortalNetwork.get(currentLevel);
    PortalNetwork.Key key =
        new PortalNetwork.Key(
            GlobalPos.of(currentLevel.dimension(), bottomMiddle(entryState, portalEntryPos)),
            entryState.getValue(FACING));
    PortalNetwork.Key partner = network.partner(key);
    if (partner == null) {
      return null;
    }
    ServerLevel destinationLevel = currentLevel.getServer().getLevel(partner.pos().dimension());
    BlockPos destinationBottom = partner.pos().pos();
    if (destinationLevel == null
        || !portalStands(destinationLevel, destinationBottom, partner.facing(), true)) {
      network.remove(partner);
      network.syncLoaded(currentLevel.getServer());
      return getPortalDestination(currentLevel, entity, portalEntryPos);
    }

    BlockPos sourceBottom = bottomMiddle(entryState, portalEntryPos);
    Direction facing = partner.facing();
    Vec3 center =
        new Vec3(
            destinationBottom.getX() + 0.5,
            destinationBottom.getY(),
            destinationBottom.getZ() + 0.5);
    Vec3 front =
        center.add(facing.getStepX() * ARRIVAL_DISTANCE, 0.0, facing.getStepZ() * ARRIVAL_DISTANCE);
    Vec3 back =
        center.add(
            facing.getOpposite().getStepX() * ARRIVAL_DISTANCE,
            0.0,
            facing.getOpposite().getStepZ() * ARRIVAL_DISTANCE);

    Vec3 arrival;
    float yaw;
    boolean inOpening;
    if (canStand(destinationLevel, entity, front)) {
      arrival = front;
      yaw = facing.toYRot();
      inOpening = false;
    } else if (canStand(destinationLevel, entity, back)) {
      arrival = back;
      yaw = facing.getOpposite().toYRot();
      inOpening = false;
    } else {
      arrival = center;
      yaw = facing.toYRot();
      inOpening = true;
    }

    currentLevel.playSound(
        null,
        sourceBottom.getX() + 0.5,
        sourceBottom.getY() + 0.5,
        sourceBottom.getZ() + 0.5,
        TRAVEL_SOUND,
        SoundSource.BLOCKS,
        TRAVEL_VOLUME,
        TRAVEL_PITCH);
    boolean openingArrival = inOpening;
    PortalNetwork.Key arrivalKey = partner;
    TeleportTransition.PostTeleportTransition post =
        teleported -> {
          teleported.setPortalCooldown();
          if (openingArrival) {
            PortalArrival.mark(teleported, arrivalKey, teleported.level().getGameTime());
          }
          destinationLevel.playSound(
              null,
              destinationBottom.getX() + 0.5,
              destinationBottom.getY() + 0.5,
              destinationBottom.getZ() + 0.5,
              TRAVEL_SOUND,
              SoundSource.BLOCKS,
              TRAVEL_VOLUME,
              TRAVEL_PITCH);
        };
    return new TeleportTransition(destinationLevel, arrival, Vec3.ZERO, yaw, 0.0F, post);
  }

  private static boolean canStand(ServerLevel level, Entity entity, Vec3 feet) {
    EntityDimensions dimensions = entity.getDimensions(entity.getPose());
    AABB box = dimensions.makeBoundingBox(feet);
    // Collision checks skip unloaded chunks, and the arrival can be a chunk away from the portal.
    BlockPos.betweenClosedStream(box.inflate(1.0)).forEach(level::getChunkAt);
    if (!level.noCollision(entity, box)
        || level.getBlockStates(box).anyMatch(state -> state.getFluidState().is(FluidTags.LAVA))) {
      return false;
    }
    Vec3 move = feet.subtract(entity.position());
    for (Entity rider : entity.getIndirectPassengers()) {
      if (!level.noCollision(rider, rider.getBoundingBox().move(move))) {
        return false;
      }
    }
    BlockPos pos = BlockPos.containing(feet);
    for (int depth = 1; depth <= 2; depth++) {
      BlockPos floor = pos.below(depth);
      if (level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
    if (!state.getValue(LINKED)
        || state.getValue(COLUMN) != PortalColumn.MIDDLE
        || state.getValue(ROW) != 0) {
      return;
    }
    Direction facing = state.getValue(FACING);
    Direction side = facing.getClockWise();
    double centerX = pos.getX() + 0.5;
    double centerZ = pos.getZ() + 0.5;
    if (random.nextInt(6) == 0) {
      for (int i = 0; i < 2; i++) {
        double along = (random.nextDouble() - 0.5) * (30.0 / 16.0);
        double up = random.nextDouble() * (38.0 / 16.0);
        double out = (random.nextDouble() - 0.5) * 0.08;
        double x = centerX + side.getStepX() * along + facing.getStepX() * out;
        double z = centerZ + side.getStepZ() * along + facing.getStepZ() * out;
        level.addParticle(
            MOTE, x, pos.getY() + up, z, 0.0, 0.015 + random.nextDouble() * 0.02, 0.0);
      }
    }
    if (random.nextInt(180) == 0) {
      level.playLocalSound(
          centerX,
          pos.getY() + 1.0,
          centerZ,
          SoundEvents.PORTAL_AMBIENT,
          SoundSource.BLOCKS,
          0.12F,
          1.35F,
          false);
    }
  }
}
