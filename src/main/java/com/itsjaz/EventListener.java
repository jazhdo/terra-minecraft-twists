package com.itsjaz;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.google.common.collect.ImmutableSet;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid = Main.MODID)
public class EventListener {
    private static final Random random = new Random();
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Main.MODID);
    private static final Supplier<AttachmentType<Boolean>> RANDOM_CHUNKS_DATA = ATTACHMENT_TYPES.register("random_chunks_data", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("random_chunks_data")).copyOnDeath().build());
    public  static final Supplier<AttachmentType<List<String>>> PLAYER_USED_RECIPES = ATTACHMENT_TYPES.register(
        "player_used_recipes",
        () -> AttachmentType.builder(() -> (List<String>) new ArrayList<String>()).serialize(Codec.list(Codec.STRING).fieldOf("player_used_recipes")).sync(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list())).copyOnDeath().build()
    );
    private static boolean randomChunksBlocksGenerated = false;
    private static ImmutableSet<BlockState> allPossibleBlockStates;
    private static final ImmutableSet<Block> allPossibleBlockStatesBlacklist = ImmutableSet.of(Blocks.SPAWNER, Blocks.LADDER, Blocks.SMALL_AMETHYST_BUD, Blocks.SNOW, Blocks.LILY_PAD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER, Blocks.CHORUS_FLOWER,
                Blocks.CHORUS_PLANT, Blocks.CACTUS, Blocks.PISTON_HEAD, Blocks.BAMBOO, Blocks.COMPARATOR, Blocks.REPEATER, Blocks.AZALEA, Blocks.SHELF_MUSHROOM, Blocks.FLOWERING_AZALEA, Blocks.SCAFFOLDING, Blocks.PALE_MOSS_CARPET, Blocks.COCOA, Blocks.BIG_DRIPLEAF, Blocks.BIG_DRIPLEAF_STEM,
                Blocks.SMALL_DRIPLEAF, Blocks.SEA_PICKLE);
    private record XYZLocation(double x, double y, double z) {
        XYZLocation(ServerPlayer player) {
            this(player.getX(), player.getY(), player.getZ());
        }
    }
    private static HashMap<String, XYZLocation> previousTickPlayerLocations = new HashMap<>();
    private static Map<Character, Set<Block>> blocksWithChars = new HashMap<>();
    private static final BlockState airState = Blocks.AIR.defaultBlockState();

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        if (!randomChunksBlocksGenerated) {
            randomChunksBlocksGenerated = true;

            // Get all blocks for randomization
            allPossibleBlockStates = BuiltInRegistries.BLOCK.stream().filter((Block block) -> {
                BlockState state = block.defaultBlockState();
                return !(state.isAir() || state.hasProperty(BlockStateProperties.BED_PART) || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || block instanceof BaseCoralWallFanBlock || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ||
                state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0.0f || block instanceof CarpetBlock || block instanceof FallingBlock || block instanceof PressurePlateBlock || allPossibleBlockStatesBlacklist.contains(block));
            }).map((block -> block.defaultBlockState())).collect(ImmutableSet.toImmutableSet());

            // Also generate blocks with chars
            for (Block block : BuiltInRegistries.BLOCK) {
                for (String part : block.getName().getString().split(" ")) {
                    if (part.length() < 1) continue;
                    char l = part.charAt(0);
                    Set<Block> a = blocksWithChars.get(l);
                    if (a == null) a = new HashSet<>();
                    a.add(block);
                    blocksWithChars.put(l, a);
                }
            }
        }

        RecipeManager recipeManager = event.getServer().getRecipeManager();
        try {
            Field recipesField = RecipeManager.class.getDeclaredField("recipes");
            recipesField.setAccessible(true);
            recipesField.set(recipeManager, RecipeMap.createClient(recipeManager.recipeMap().values().stream().<RecipeHolder<?>>map(a -> a.value() instanceof CraftingRecipe b ? new RecipeHolder<CraftingRecipe>(a.id(), new RecipeWrapper(b)) : a).toList()));
            recipeManager.finalizeRecipeLoading(event.getServer().getWorldData().enabledFeatures());
        } catch (NoSuchFieldException | IllegalAccessException | IllegalArgumentException ex) {
            ex.printStackTrace();
            Main.LOGGER.error("Failed to replace recipes. Error: {}", ex.getMessage());
        }
    }

    @SubscribeEvent 
    public static void onPlayerCraft(PlayerEvent.ItemCraftedEvent event) {
        if (Config.SINGLE_CRAFTING_RECIPES.isTrue() && event.getEntity() instanceof ServerPlayer player) {
            List<String> usedRecipes = List.copyOf(player.getData(PLAYER_USED_RECIPES));
            usedRecipes.add(BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()).toString());
            player.setData(PLAYER_USED_RECIPES, usedRecipes);
        }
    }
    // Debug function
    // private static <T> String list2String(List<T> i, Function<T, String> stringify) {
    //     String o = "";
    //     for (T a : i) o += stringify.apply(a) + ", ";
    //     return "{" + o.substring(0, o.length() - 2) + "}";
    // }

    @SubscribeEvent
    public static void onPlayerEnteringSection(PlayerEvent.EnteringSection event) {
        // If there is no chunk navigation
        if (Config.RANDOM_CHUNKS.isFalse() || !event.didChunkChange()) return;

        if (event.getEntity() instanceof ServerPlayer player) {
            ChunkPos chunk = event.getNewPos().chunk();
            ServerLevel level = player.level();
            ChunkAccess chunkAccess = level.getChunk(chunk.x(), chunk.z());
            if (!Boolean.TRUE.equals(chunkAccess.getExistingDataOrNull(RANDOM_CHUNKS_DATA))) {
                chunkAccess.setData(RANDOM_CHUNKS_DATA, true);
                setChunk(chunk, (BlockState) allPossibleBlockStates.toArray()[random.nextInt(allPossibleBlockStates.size())], level);
            }
        }
    }

    private static void setChunk(ChunkPos chunk, BlockState block, ServerLevel level) {
        MutableBlockPos blockPos = new MutableBlockPos();

        int minX = chunk.getMinBlockX(), minY = level.getMinY(), minZ = chunk.getMinBlockZ(), maxX = chunk.getMaxBlockX(), maxY = level.getMaxY(), maxZ = chunk.getMaxBlockZ();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    blockPos.set(x, y, z);
                    BlockState state = level.getBlockState(blockPos);
                    if (state.isAir() || state.getDestroySpeed(level, blockPos) < 0 || !state.getFluidState().isEmpty() || state.hasBlockEntity()) continue;
                    level.setBlock(blockPos, block, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static <T> T getRandom(List<T> list) {
        if (list.isEmpty()) throw new IllegalArgumentException("A list has to have more than one element to be able to have a random value selected from it.");
        return list.get(random.nextInt(0, list.size()));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (Config.FLOOR_IS_HELD_BLOCK.isTrue()) {
                ItemStack item = player.getMainHandItem();
                if (!item.isEmpty() && item.getItem() instanceof BlockItem blockItem) {
                    BlockState blockState = blockItem.getBlock().defaultBlockState();
                    if (allPossibleBlockStates.contains(blockState)) player.level().setBlock(player.blockPosition().below(), blockState, Block.UPDATE_ALL);
                }
            }
            if (Config.WALKING_ENCHANTS_ITEMS.isTrue() && previousTickPlayerLocations.containsKey(player.getName().getString()) && !previousTickPlayerLocations.get(player.getName().getString()).equals(new XYZLocation(player))) {
                Inventory inv = player.getInventory();
                List<Integer> slots = new ArrayList<>();
                for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) slots.add(i);
                if (!slots.isEmpty()) {
                    ItemStack item = inv.getItem(getRandom(slots));
                    List<Holder.Reference<Enchantment>> enchantments = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
                    if (!enchantments.isEmpty()) {
                        Holder<Enchantment> enchantment = getRandom(enchantments);
                        item.enchant(enchantment, item.getEnchantmentLevel(enchantment) + 1);
                    }
                }
            }
        }
    }

    private static int SOALTick = 0;
    private static char SOALLetter;
    private record DimensionSafeChunkPos(ResourceKey<Level> dimension, ChunkPos chunkPos) {}
    private record SavedChunk(List<PalettedContainer<BlockState>> chunks, List<CompoundTag> blockEntities) {}
    private static Map<DimensionSafeChunkPos, SavedChunk> SOALChunks = new HashMap<>();
    private enum SOALStage {
        WAITING(Config.STEP_ON_A_LETTER_WAIT),
        SPINNING(10),
        COUNTDOWN(Config.STEP_ON_A_LETTER_COUNTDOWN),
        REMOVED(Config.STEP_ON_A_LETTER_REMOVE_LENGTH);

        private boolean which;
        private int seconds;
        private ConfigValue<Integer> configValue;

        SOALStage(int seconds) {
            this.which = true;
            this.seconds = seconds;
        }
        SOALStage(ConfigValue<Integer> configValue) {
            this.which = false;
            this.configValue = configValue;
        }

        public Integer getTime() {
            return which ? seconds : configValue.get();
        }
        public SOALStage next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }
    private static boolean SOALActive = false;
    private static SOALStage SOALCurrentStage = SOALStage.WAITING;
    @SubscribeEvent 
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        previousTickPlayerLocations = new HashMap<String, XYZLocation>();
        forAllPlayers(server, p -> previousTickPlayerLocations.put(p.getName().getString(), new XYZLocation(p)));

        // Check tick for whether or not its been 2 minutes
        if (Config.STEP_ON_A_LETTER.isTrue()) {
            if (!SOALActive) SOALActive = true;
            SOALTick++;
            int second = SOALTick / 20;
            boolean onSecond = SOALTick % 20 == 0;
            if (onSecond) {
                if (second == SOALCurrentStage.getTime()) {
                    second = 0;
                    SOALTick = 0;
                    switch (SOALCurrentStage) {
                        case COUNTDOWN -> {
                            Set<Block> okBlocks = blocksWithChars.get(SOALLetter);
                            MutableBlockPos blockPos = new MutableBlockPos();
                            for (DimensionSafeChunkPos chunk : server.getPlayerList().getPlayers().stream().<DimensionSafeChunkPos>mapMulti((p, a) -> {
                                ChunkPos b = ChunkPos.containing(p.getOnPos());
                                int cz = b.z(), cx = b.x();
                                for (int x = cx - 2; x <= cx + 2; x++) for (int z = cz - 2; z <= cz + 2; z++) a.accept(new DimensionSafeChunkPos(p.level().dimension(), new ChunkPos(x, z)));
                            }).collect(Collectors.toSet())) {
                                ServerLevel level = server.getLevel(chunk.dimension());
                                ChunkPos chunkPos = chunk.chunkPos();
                                ServerChunkCache chunkSource = level.getChunkSource();
                                LevelChunk levelChunk = chunkSource.getChunk(chunkPos.x(), chunkPos.z(), false);
                                if (levelChunk == null) continue;
                                SOALChunks.put(chunk, new SavedChunk(List.of(levelChunk.getSections()).stream().map(s -> s.getStates().copy()).toList(), levelChunk.getBlockEntities().values().stream().map(b -> b.saveWithFullMetadata(level.registryAccess())).toList()));

                                for (int i = 0; i < levelChunk.getSectionsCount(); i++) {
                                    int worldY = SectionPos.sectionToBlockCoord(levelChunk.getSectionYFromSectionIndex(i));
                                    LevelChunkSection section = levelChunk.getSection(i);
                                    forSection((x, y, z) -> {
                                        BlockState currentBlockState = section.getBlockState(x, y, z);
                                        if (!okBlocks.contains(currentBlockState.getBlock())) {
                                            blockPos.set(chunkPos.getBlockX(x), worldY + y, chunkPos.getBlockZ(z));
                                            if (currentBlockState.hasBlockEntity()) levelChunk.removeBlockEntity(blockPos);
                                            level.setBlock(blockPos, airState, Block.UPDATE_CLIENTS);
                                        }
                                    });
                                }

                                levelChunk.markUnsaved();
                                sendChunkUpdateToClient(chunkSource, chunkPos, levelChunk, level);
                            }
                            forAllPlayers(server, p -> sendTitle(p, 5, 10, 30, Component.literal("Gone!"), Component.empty()));
                        }
                        case REMOVED -> {
                            for (Entry<DimensionSafeChunkPos, SavedChunk> chunks : SOALChunks.entrySet()) {
                                DimensionSafeChunkPos dimensionSafeChunkPos = chunks.getKey();
                                ServerLevel level = server.getLevel(dimensionSafeChunkPos.dimension());
                                ChunkPos chunkPos = dimensionSafeChunkPos.chunkPos();
                                SavedChunk savedChunk = chunks.getValue();
                                List<PalettedContainer<BlockState>> palettedContainerChunks = savedChunk.chunks();
                                ServerChunkCache chunkSource = level.getChunkSource();
                                LevelChunk levelChunk = chunkSource.getChunk(chunkPos.x(), chunkPos.z(), true);

                                LevelChunkSection[] sections = levelChunk.getSections();
                                for (int i = 0; i < sections.length; i++) {
                                    // LevelChunkSection section = sections[i];
                                    PalettedContainer<BlockState> palettedContainer = palettedContainerChunks.get(i);
                                    int bx = chunkPos.getMinBlockX(), by = SectionPos.sectionToBlockCoord(levelChunk.getSectionYFromSectionIndex(i)), bz = chunkPos.getMinBlockZ();
                                    MutableBlockPos blockPos = new MutableBlockPos();
                                    forSection((Integer x, Integer y, Integer z) -> {
                                        blockPos.set(bx + x, by + y, bz + z);
                                        level.setBlock(blockPos, palettedContainer.get(x, y, z), Block.UPDATE_CLIENTS);
                                    });
                                }

                                for (CompoundTag tag : savedChunk.blockEntities()) {
                                    BlockPos pos = BlockEntity.getPosFromTag(chunkPos, tag);
                                    levelChunk.addAndRegisterBlockEntity(BlockEntity.loadStatic(pos, levelChunk.getBlockState(pos), tag, level.registryAccess()));
                                }

                                sendChunkUpdateToClient(chunkSource, chunkPos, levelChunk, level);
                                levelChunk.markUnsaved();
                            }
                            SOALChunks.clear();
                        }
                        default -> {}
                    }
                    SOALCurrentStage = SOALCurrentStage.next();
                }
            }
            switch (SOALCurrentStage) {
                case SPINNING -> {
                    if (SOALTick % 5 == 0) {
                        SOALLetter = new ArrayList<>(blocksWithChars.keySet()).get(random.nextInt(blocksWithChars.size()));
                        sendServerWideTitle(server, 0, 5, 0, Component.literal(String.valueOf(SOALLetter)), Component.literal("Spinning...").withColor(TextColor.GRAY));
                    }
                }
                case COUNTDOWN -> {
                    if (onSecond) {
                        sendServerWideTitle(server, 0, 15, 5, Component.literal(String.valueOf(SOALLetter)), Component.literal("Gone in " + Integer.toString(SOALCurrentStage.getTime() - second) + "s").withColor(TextColor.GOLD));
                        forAllPlayers(server, p -> p.level().playSound(null, p.getOnPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 1.5F));
                    }
                }
                default -> {}
            }
        } else if (SOALActive) {
            SOALActive = false;
            SOALTick = 0;
            SOALCurrentStage = SOALStage.WAITING;
        }
    }
    private static void sendChunkUpdateToClient(ServerChunkCache chunkSource, ChunkPos chunkPos, LevelChunk levelChunk, ServerLevel level) {
        for (ServerPlayer p : chunkSource.chunkMap.getPlayers(chunkPos, false)) p.connection.send(new ClientboundLevelChunkWithLightPacket(levelChunk, level.getLightEngine(), null, null));
    }

    @SubscribeEvent 
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (Config.PLACED_BLOCK_REPLACES_CHUNK.isTrue() && event.getEntity() instanceof ServerPlayer player) {
            BlockState block = event.getPlacedBlock();
            if (allPossibleBlockStates.contains(block)) {
                BlockPos blockPos = event.getBlockSnapshot().getPos();
                setChunk(ChunkPos.containing(blockPos), block, player.level());
            }
        }
    }

    @SubscribeEvent 
    public static void onAdvancementEarn(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Identifier id = event.getAdvancement().id();
            switch (Config.GOAL.get()) {
                case Config.Goal.GAME_END -> {
                    if (id.equals(Identifier.withDefaultNamespace("end/kill_dragon"))) reachedGoal(player);
                }
                case Config.Goal.DIAMONDS -> {
                    if (id.equals(Identifier.withDefaultNamespace("story/mine_diamond"))) reachedGoal(player);
                }
            }
        }
    }

    public static void reachedGoal(ServerPlayer player) {
        Main.LOGGER.info("Player {} has completed the challenge.", player.getName().getString());
        Config.WinText winText = Config.WIN_TEXT.get();
        sendTitle(player, 10, 70, 20, Component.literal(winText.getText()).withColor(TextColor.GREEN), winText.getSecondary() == null ? Component.empty() : Component.literal(winText.getSecondary()).withColor(TextColor.DARK_GREEN));
    }
    private static void sendServerWideTitle(MinecraftServer server, int fadeIn, int stay, int fadeOut, Component title, Component subtitle) {
        forAllPlayers(server, p -> sendTitle(p, fadeIn, stay, fadeOut, title, subtitle));
    }
    private static void forAllPlayers(MinecraftServer server, Consumer<ServerPlayer> task) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) task.accept(p);
    }
    @FunctionalInterface 
    private interface TriConsumer<A, B, C> {
        void accept(A a, B b, C c);
    }
    private static void forSection(TriConsumer<Integer, Integer, Integer> consumer) {
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) consumer.accept(x, y, z);
    }
    private static void sendTitle(ServerPlayer player, int fadeIn, int stay, int fadeOut, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}
