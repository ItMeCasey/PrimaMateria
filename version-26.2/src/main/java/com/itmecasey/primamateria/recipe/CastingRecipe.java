package com.itmecasey.primamateria.recipe;

import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModContent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * {@code primamateria:casting}: a casting tray with {@code pattern} fitted turns {@code amount} mB of {@code fluid} into an item
 * after it has cooled. When {@code pattern} is omitted it defaults to {@code primamateria:ingot_pattern}. Other mods and
 * datapacks can specify any pattern item id to extend casting trays cleanly.
 */
public record CastingRecipe(Identifier fluid, Identifier pattern, int amount, Identifier result, int time, boolean consumePattern) implements Recipe<NoInput> {
    public static final MapCodec<CastingRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("fluid").forGetter(CastingRecipe::fluid),
            Identifier.CODEC.optionalFieldOf("pattern", ModContent.id(Ids.INGOT_PATTERN)).forGetter(CastingRecipe::pattern),
            Codec.intRange(1, 4000).fieldOf("amount").forGetter(CastingRecipe::amount),
            ItemRef.CODEC.fieldOf("result").forGetter(CastingRecipe::result),
            Codec.intRange(1, 72000).fieldOf("time").forGetter(CastingRecipe::time),
            Codec.BOOL.optionalFieldOf("consume_pattern", false).forGetter(CastingRecipe::consumePattern))
            .apply(i, CastingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CastingRecipe> STREAM_CODEC = StreamCodec.of(
            (buf, r) -> {
                buf.writeUtf(r.fluid.toString());
                buf.writeUtf(r.pattern.toString());
                buf.writeVarInt(r.amount);
                buf.writeUtf(r.result.toString());
                buf.writeVarInt(r.time);
                buf.writeBoolean(r.consumePattern);
            },
            buf -> new CastingRecipe(Identifier.parse(buf.readUtf()), Identifier.parse(buf.readUtf()),
                    buf.readVarInt(), Identifier.parse(buf.readUtf()), buf.readVarInt(), buf.readBoolean()));

    public static final RecipeSerializer<CastingRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);
    public static final RecipeType<CastingRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return "primamateria:casting";
        }
    };

    @Override
    public boolean matches(NoInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(NoInput input) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public RecipeSerializer<? extends Recipe<NoInput>> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public RecipeType<? extends Recipe<NoInput>> getType() {
        return TYPE;
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }
}
