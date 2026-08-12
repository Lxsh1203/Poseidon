package com.example.poseidon.client;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 海神头盔着色源
 * - 平时：黑色（钻石形态）
 * - 在水/雨里（激流触发条件）：蓝色（下界合金+海神形态）
 */
public record PoseidonArmorTintSource(int placeholder) implements ItemTintSource {
    public PoseidonArmorTintSource() {
        this(0xFFFFFFFF);
    }

    private static final int COLOR_BLACK = 0xFF101018;
    private static final int COLOR_BLUE = 0xFF1E90FF;

    public static final MapCodec<PoseidonArmorTintSource> MAP_CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Codec.INT.optionalFieldOf("placeholder", 0).forGetter(PoseidonArmorTintSource::placeholder)
            ).apply(instance, PoseidonArmorTintSource::new)
    );

    @Override
    public MapCodec<? extends ItemTintSource> type() {
        return MAP_CODEC;
    }

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel clientLevel, @Nullable LivingEntity livingEntity) {
        if (livingEntity != null) {
            // 和激流附魔相同的触发条件：在水里或被雨淋到
            if (livingEntity.isInWaterOrRain()) {
                return COLOR_BLUE;
            }
        }
        return COLOR_BLACK;
    }
}
