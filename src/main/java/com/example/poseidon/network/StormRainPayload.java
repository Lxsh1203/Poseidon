package com.example.poseidon.network;

import com.example.poseidon.PoseidonMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * 雨天网络包：客户端 → 服务端
 * 海神手持三叉戟按 G 键时发送，服务端将天气切换为雨天（持续 6000 tick = 1/4 游戏日）
 */
public record StormRainPayload() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StormRainPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PoseidonMod.MOD_ID, "storm_rain"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StormRainPayload> STREAM_CODEC =
            StreamCodec.unit(new StormRainPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
