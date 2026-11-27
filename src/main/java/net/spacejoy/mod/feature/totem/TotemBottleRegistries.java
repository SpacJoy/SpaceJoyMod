package net.spacejoy.mod.feature.totem;

import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.spacejoy.mod.SpaceJoyMod;

/**
 * 「能力图腾 → 经验瓶」这条链上要注册的三样东西：数据组件、物品、配方序列化器。
 *
 * <p>注册动作本身不判 EA 是否安装：注册表是静态的，条件注册会让存档里的物品 id 忽有忽无。
 * 是否启用功能由 {@link AbilityTotemRecycle} 在配方匹配时判断。
 */
public final class TotemBottleRegistries {
    private TotemBottleRegistries() {
    }

    public static final ResourceKey<DataComponentType<?>> BOTTLE_XP_KEY =
            ResourceKey.create(Registries.DATA_COMPONENT_TYPE,
                    Identifier.fromNamespaceAndPath(SpaceJoyMod.MOD_ID, "bottle_experience"));

    /**
     * 瓶子里装了多少点经验。
     *
     * <p>原版经验瓶（{@code Items.EXPERIENCE_BOTTLE}）不存储经验量、投掷时固定给 3~11 点，
     * 所以这里必须自己带一个组件，否则「图腾换经验」根本传不出数值。
     */
    public static final DataComponentType<Integer> BOTTLE_XP =
            Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, BOTTLE_XP_KEY,
                    DataComponentType.<Integer>builder()
                            .persistent(Codec.INT)
                            .networkSynchronized(StreamCodec.of(
                                    (buf, v) -> buf.writeVarInt(v), buf -> buf.readVarInt()))
                            .build());

    public static final ResourceKey<Item> EXPERIENCE_BOTTLE_KEY =
            ResourceKey.create(Registries.ITEM,
                    Identifier.fromNamespaceAndPath(SpaceJoyMod.MOD_ID, "ability_experience_bottle"));

    /**
     * 带经验量的经验瓶。
     *
     * <p>物品对象必须在 {@link #init()} 里带上 id 再注册：{@code Item.Properties} 的
     * 描述键是从 id 派生的，先 new 后 setId 会拿到错误的翻译键前缀。
     */
    public static AbilityExperienceBottleItem experienceBottle;

    public static final ResourceKey<RecipeSerializer<?>> RECIPE_SERIALIZER_KEY =
            ResourceKey.create(Registries.RECIPE_SERIALIZER,
                    Identifier.fromNamespaceAndPath(SpaceJoyMod.MOD_ID, "crafting_special_totem_recycle"));

    /** 把一张能力图腾换成经验瓶的配方序列化器（无参，数据包里只有 type 一行）。 */
    public static final RecipeSerializer<TotemBottleRecipe> RECIPE_SERIALIZER =
            new RecipeSerializer<>(TotemBottleRecipe.MAP_CODEC, TotemBottleRecipe.STREAM_CODEC);

    private static boolean initialized;

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        experienceBottle = Registry.register(BuiltInRegistries.ITEM, EXPERIENCE_BOTTLE_KEY,
                new AbilityExperienceBottleItem(new Item.Properties().setId(EXPERIENCE_BOTTLE_KEY)));
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, RECIPE_SERIALIZER_KEY, RECIPE_SERIALIZER);
        // 放进原版「工具与实用」页：原版经验瓶就在那边，玩家不会为了找它到处翻页。
        AbilityExperienceBottleItem.registerCreativeTabEntry(CreativeModeTabs.TOOLS_AND_UTILITIES);
    }
}
