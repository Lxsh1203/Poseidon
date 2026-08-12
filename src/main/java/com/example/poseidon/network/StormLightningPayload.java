package com.example.poseidon.network;

import com.example.poseidon.PoseidonMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * 引雷网络包：客户端 → 服务端
 * 海神手持三叉戟按 R 键时发送，服务端在准心位置召唤闪电
 */
public record StormLightningPayload() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StormLightningPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PoseidonMod.MOD_ID, "storm_lightning"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StormLightningPayload> STREAM_CODEC =
            StreamCodec.unit(new StormLightningPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
