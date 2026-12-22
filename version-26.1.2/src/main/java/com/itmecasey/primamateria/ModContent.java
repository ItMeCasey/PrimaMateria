package com.itmecasey.primamateria;

import com.itmecasey.barelycore.api.registration.BarelyCoreRegistrations;
import com.itmecasey.barelycore.api.registration.BarelyCoreTabs;
import com.itmecasey.primamateria.block.AutoHammerBlock;
import com.itmecasey.primamateria.block.BarrelBlock;
import com.itmecasey.primamateria.block.CastingTrayBlock;
import com.itmecasey.primamateria.block.CrucibleBlock;
import com.itmecasey.primamateria.block.DriveBlock;
import com.itmecasey.primamateria.block.SieveBlock;
import com.itmecasey.primamateria.blockentity.AutoHammerBlockEntity;
import com.itmecasey.primamateria.blockentity.BarrelBlockEntity;
import com.itmecasey.primamateria.blockentity.CastingTrayBlockEntity;
import com.itmecasey.primamateria.blockentity.CrucibleBlockEntity;
import com.itmecasey.primamateria.blockentity.DriveBlockEntity;
import com.itmecasey.primamateria.blockentity.SieveBlockEntity;
import com.itmecasey.primamateria.item.HammerItem;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import com.itmecasey.primamateria.view.DriveKind;

/**
 * Every block, item and sound the mod adds, built once and handed to the loader's registry event. The ids come from {@link Ids}
 * and are frozen.
 *
 * <p>Scaffold state: every block is a plain placeholder {@link Block} and every item a plain {@link Item}. Workstream A replaces
 * the constructor calls in {@link #makeBlock} and {@link #makeItem} with the real classes (and adds block entity types, recipe
 * types and the brine fluid in its own registration methods); the ids, the maps and the register methods stay as they are.
 */
public final class ModContent {
    public static final String MODID = Ids.MODID;

    /** The tool material behind each hammer tier (mining speed and attack bonus); durability comes from {@link Ids#HAMMER_DURABILITY}. */
    private static final ToolMaterial[] HAMMER_MATERIALS = {ToolMaterial.WOOD, ToolMaterial.STONE, ToolMaterial.COPPER, ToolMaterial.IRON,
            ToolMaterial.DIAMOND, ToolMaterial.NETHERITE};

    /** Blocks by id path, populated during registration in {@link Ids#BLOCKS} order. */
    public static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    /** Items by id path, populated during registration: block items first, then {@link Ids#ITEMS}. */
    public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    /** Sound events by id path, populated during registration in {@link Ids#SOUNDS} order. */
    public static final Map<String, SoundEvent> SOUNDS = new LinkedHashMap<>();

    private static final Map<String, Supplier<Block>> BLOCK_SUPPLIERS = new LinkedHashMap<>();
    private static final Map<String, Supplier<Item>> ITEM_SUPPLIERS = new LinkedHashMap<>();
    private static final Map<String, Supplier<SoundEvent>> SOUND_SUPPLIERS = new LinkedHashMap<>();

    /** The sieve's block entity type (populated when block entity types register). */
    public static BlockEntityType<SieveBlockEntity> SIEVE_BE;
    /** The block entity type of both barrels. */
    public static BlockEntityType<BarrelBlockEntity> BARREL_BE;
    /** The auto hammer's block entity type. */
    public static BlockEntityType<AutoHammerBlockEntity> AUTO_HAMMER_BE;
    /** The three drives' block entity types (one class, one type per kind). */
    public static BlockEntityType<DriveBlockEntity> WINDUP_DRIVE_BE;
    public static BlockEntityType<DriveBlockEntity> FURNACE_DRIVE_BE;
    public static BlockEntityType<DriveBlockEntity> POWERED_DRIVE_BE;
    /** The crucible's and the casting tray's block entity types. */
    public static BlockEntityType<CrucibleBlockEntity> CRUCIBLE_BE;
    public static BlockEntityType<CastingTrayBlockEntity> TRAY_BE;

    private ModContent() {
    }

    /** The block entity type of a drive kind. */
    public static BlockEntityType<DriveBlockEntity> driveType(DriveKind kind) {
        return switch (kind) {
            case WINDUP -> WINDUP_DRIVE_BE;
            case FURNACE -> FURNACE_DRIVE_BE;
            default -> POWERED_DRIVE_BE;
        };
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    public static Block block(String name) {
        Block block = BLOCKS.get(name);
        return block != null ? block : BLOCK_SUPPLIERS.get(name).get();
    }

    public static Item item(String name) {
        Item item = ITEMS.get(name);
        return item != null ? item : ITEM_SUPPLIERS.get(name).get();
    }

    public static SoundEvent sound(String name) {
        SoundEvent sound = SOUNDS.get(name);
        return sound != null ? sound : SOUND_SUPPLIERS.get(name).get();
    }

    private static Block makeBlock(String name, BlockBehaviour.Properties props) {
        if (name.equals(Ids.SIEVE)) {
            return new SieveBlock(props);
        }
        if (name.equals(Ids.WOODEN_BARREL) || name.equals(Ids.CLAY_BARREL)) {
            return new BarrelBlock(props, name.equals(Ids.CLAY_BARREL));
        }
        if (name.equals(Ids.AUTO_HAMMER)) {
            return new AutoHammerBlock(props);
        }
        if (name.equals(Ids.WINDUP_DRIVE)) {
            return new DriveBlock(props, DriveKind.WINDUP);
        }
        if (name.equals(Ids.FURNACE_DRIVE)) {
            return new DriveBlock(props, DriveKind.FURNACE);
        }
        if (name.equals(Ids.POWERED_DRIVE)) {
            return new DriveBlock(props, DriveKind.POWERED);
        }
        if (name.equals(Ids.CRUCIBLE)) {
            return new CrucibleBlock(props);
        }
        if (name.equals(Ids.CASTING_TRAY)) {
            return new CastingTrayBlock(props);
        }
        if (isMachine(name)) {
            // workstream C: a shell the machine renderer is bound to; workstream A's real blocks replace these
            return new com.itmecasey.primamateria.block.MachinePreviewBlock(props, shapeOf(name));
        }
        return new Block(props);
    }

    private static boolean isMachine(String name) {
        return switch (name) {
            case Ids.WOODEN_BARREL, Ids.CLAY_BARREL, Ids.CRUCIBLE, Ids.CASTING_TRAY, Ids.WINDUP_DRIVE, Ids.FURNACE_DRIVE,
                    Ids.POWERED_DRIVE, Ids.AUTO_HAMMER -> true;
            default -> false;
        };
    }

    private static net.minecraft.world.phys.shapes.VoxelShape shapeOf(String name) {
        return switch (name) {
            case Ids.WOODEN_BARREL -> ModShapes.WOODEN_BARREL;
            case Ids.CLAY_BARREL -> ModShapes.CLAY_BARREL;
            case Ids.CRUCIBLE -> ModShapes.CRUCIBLE;
            case Ids.CASTING_TRAY -> ModShapes.CASTING_TRAY;
            case Ids.WINDUP_DRIVE -> ModShapes.WINDUP_DRIVE;
            case Ids.FURNACE_DRIVE -> ModShapes.FURNACE_DRIVE;
            case Ids.POWERED_DRIVE -> ModShapes.POWERED_DRIVE;
            default -> ModShapes.AUTO_HAMMER;
        };
    }

    private static Item makeItem(String name, Item.Properties props) {
        int hammer = Ids.HAMMERS.indexOf(name);
        if (hammer >= 0) {
            ToolMaterial material = HAMMER_MATERIALS[hammer];
            return new HammerItem(material.applyToolProperties(props, HammerItem.MINEABLE, 3.0F + material.attackDamageBonus(), -3.2F, 0.0F)
                    .durability(Ids.HAMMER_DURABILITY.get(hammer)), hammer + 1);
        }
        for (String fluid : Ids.FLUIDS) {
            if (name.equals(fluid + "_bucket")) {
                // a real bucket: it places and picks up the real fluid; it empties back to a vanilla bucket
                return com.itmecasey.primamateria.fluid.ModFluids.makeBucket(fluid,
                        props.craftRemainder(net.minecraft.world.item.Items.BUCKET).stacksTo(1));
            }
        }
        if (name.equals(Ids.CLAY_BUCKET)) {
            return new com.itmecasey.primamateria.item.ClayBucketItem(net.minecraft.world.level.material.Fluids.EMPTY, props.stacksTo(16));
        }
        if (name.equals(Ids.CLAY_WATER_BUCKET) || name.equals(Ids.CLAY_LAVA_BUCKET)) {
            return new com.itmecasey.primamateria.item.ClayBucketItem(name.equals(Ids.CLAY_WATER_BUCKET)
                    ? net.minecraft.world.level.material.Fluids.WATER : net.minecraft.world.level.material.Fluids.LAVA,
                    props.craftRemainder(item(Ids.CLAY_BUCKET)).stacksTo(1));
        }
        if (Ids.MESHES.contains(name)) {
            return new Item(props.stacksTo(1));
        }
        return new Item(props);
    }

    private static BlockBehaviour.Properties blockProps(String name) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id(name)));
        return switch (name) {
            case Ids.STONE_MEAL, Ids.PALE_SAND -> p.mapColor(MapColor.SAND).strength(0.5F).sound(SoundType.SAND);
            case Ids.SCORIA -> p.mapColor(MapColor.NETHER).strength(0.6F).sound(SoundType.GRAVEL);
            case Ids.SIEVE, Ids.WOODEN_BARREL, Ids.AUTO_HAMMER, Ids.WINDUP_DRIVE ->
                    p.mapColor(MapColor.WOOD).strength(2.0F, 3.0F).sound(SoundType.WOOD).noOcclusion();
            case Ids.FURNACE_DRIVE, Ids.POWERED_DRIVE ->
                    p.mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops();
            default -> p.mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion()
                    .requiresCorrectToolForDrops();
        };
    }

    private static Item.Properties itemProps(String name) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id(name)));
    }

    /** Registers all blocks, items, fluids, block entities, recipes, sounds, particles and the creative tab via Barely Core. */
    public static void registerAll() {
        com.itmecasey.primamateria.fluid.ModFluids.registerAll();
        for (String name : Ids.BLOCKS) {
            BLOCK_SUPPLIERS.put(name, BarelyCoreRegistrations.register(MODID, Registries.BLOCK, name, key -> {
                Block block = makeBlock(name, blockProps(name));
                BLOCKS.put(name, block);
                return block;
            }));
            ITEM_SUPPLIERS.put(name, BarelyCoreRegistrations.register(MODID, Registries.ITEM, name, key -> {
                Item item = new BlockItem(block(name), itemProps(name).useBlockDescriptionPrefix());
                ITEMS.put(name, item);
                return item;
            }));
        }
        for (String name : Ids.ITEMS) {
            ITEM_SUPPLIERS.put(name, BarelyCoreRegistrations.register(MODID, Registries.ITEM, name, key -> {
                Item item = makeItem(name, itemProps(name));
                ITEMS.put(name, item);
                return item;
            }));
        }
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.SIEVE,
                key -> SIEVE_BE = BarelyCoreRegistrations.blockEntityType(SieveBlockEntity::new, block(Ids.SIEVE)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, "barrel",
                key -> BARREL_BE = BarelyCoreRegistrations.blockEntityType(BarrelBlockEntity::new,
                        block(Ids.WOODEN_BARREL), block(Ids.CLAY_BARREL)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.AUTO_HAMMER,
                key -> AUTO_HAMMER_BE = BarelyCoreRegistrations.blockEntityType(AutoHammerBlockEntity::new, block(Ids.AUTO_HAMMER)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.WINDUP_DRIVE,
                key -> WINDUP_DRIVE_BE = BarelyCoreRegistrations.blockEntityType(
                        (pos, state) -> new DriveBlockEntity(DriveKind.WINDUP, WINDUP_DRIVE_BE, pos, state), block(Ids.WINDUP_DRIVE)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.FURNACE_DRIVE,
                key -> FURNACE_DRIVE_BE = BarelyCoreRegistrations.blockEntityType(
                        (pos, state) -> new DriveBlockEntity(DriveKind.FURNACE, FURNACE_DRIVE_BE, pos, state), block(Ids.FURNACE_DRIVE)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.POWERED_DRIVE,
                key -> POWERED_DRIVE_BE = BarelyCoreRegistrations.blockEntityType(
                        (pos, state) -> new DriveBlockEntity(DriveKind.POWERED, POWERED_DRIVE_BE, pos, state), block(Ids.POWERED_DRIVE)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.CRUCIBLE,
                key -> CRUCIBLE_BE = BarelyCoreRegistrations.blockEntityType(CrucibleBlockEntity::new, block(Ids.CRUCIBLE)));
        BarelyCoreRegistrations.register(MODID, Registries.BLOCK_ENTITY_TYPE, Ids.CASTING_TRAY,
                key -> TRAY_BE = BarelyCoreRegistrations.blockEntityType(CastingTrayBlockEntity::new, block(Ids.CASTING_TRAY)));
        ModAnim.registerAll();
        com.itmecasey.primamateria.recipe.PrimaRecipes.registerTypes(
                (name, type) -> BarelyCoreRegistrations.register(MODID, Registries.RECIPE_TYPE, name, id -> type));
        com.itmecasey.primamateria.recipe.PrimaRecipes.registerSerializers(
                (name, ser) -> BarelyCoreRegistrations.register(MODID, Registries.RECIPE_SERIALIZER, name, id -> ser));
        for (String name : Ids.SOUNDS) {
            SOUND_SUPPLIERS.put(name, BarelyCoreRegistrations.register(MODID, Registries.SOUND_EVENT, name, key -> {
                SoundEvent sound = SoundEvent.createVariableRangeEvent(id(name));
                SOUNDS.put(name, sound);
                return sound;
            }));
        }
        BarelyCoreTabs.register(MODID, Ids.CREATIVE_TAB, Component.translatable("itemGroup." + MODID),
                () -> item(Ids.SIEVE), output -> ITEMS.forEach((name, item) -> {
                    if (obtainable(name)) {
                        output.accept(item);
                    }
                }));
    }

    /** The vanilla metals, which always have a source item. */
    private static final java.util.Set<String> VANILLA_METALS = java.util.Set.of("copper", "iron", "gold", "netherite");

    /**
     * Whether an item belongs in the creative tab: a molten bucket only when the crucible can make that metal, which needs at least
     * one item (ingot, nugget, dust or raw material) in the metal's convention tags. Metals of mods that are not installed have
     * none, so their buckets are hidden instead of listed with no way to make them.
     */
    public static boolean obtainable(String itemName) {
        for (com.itmecasey.primamateria.fluid.Metals.Metal metal : com.itmecasey.primamateria.fluid.Metals.ALL) {
            if (itemName.equals(metal.fluid() + "_bucket")) {
                if (VANILLA_METALS.contains(metal.id())) {
                    return true;
                }
                for (String kind : new String[] {"ingots", "nuggets", "dusts", "raw_materials"}) {
                    var tag = net.minecraft.tags.TagKey.create(Registries.ITEM, net.minecraft.resources.Identifier.fromNamespaceAndPath("c", kind + "/" + metal.id()));
                    if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getTagOrEmpty(tag).iterator().hasNext()) {
                        return true;
                    }
                }
                return false;
            }
        }
        return true;
    }

    public static void registerBlocks(BiConsumer<String, Block> out) {
        BLOCKS.forEach(out);
    }

    public static void registerItems(BiConsumer<String, Item> out) {
        ITEMS.forEach(out);
    }

    public static void registerBlockEntities(BiConsumer<String, BlockEntityType<?>> out) {
        out.accept(Ids.SIEVE, SIEVE_BE);
        out.accept("barrel", BARREL_BE);
        out.accept(Ids.AUTO_HAMMER, AUTO_HAMMER_BE);
        out.accept(Ids.WINDUP_DRIVE, WINDUP_DRIVE_BE);
        out.accept(Ids.FURNACE_DRIVE, FURNACE_DRIVE_BE);
        out.accept(Ids.POWERED_DRIVE, POWERED_DRIVE_BE);
        out.accept(Ids.CRUCIBLE, CRUCIBLE_BE);
        out.accept(Ids.CASTING_TRAY, TRAY_BE);
    }

    public static void registerSounds(BiConsumer<String, SoundEvent> out) {
        SOUNDS.forEach(out);
    }
}
