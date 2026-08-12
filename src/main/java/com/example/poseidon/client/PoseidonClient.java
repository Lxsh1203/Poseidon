package com.example.poseidon.client;

import com.example.poseidon.PoseidonMod;
import com.example.poseidon.network.StormLightningPayload;
import com.example.poseidon.network.StormRainPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.color.item.ItemTintSources;
import net.minecraft.client.renderer.entity.HorseRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;

public class PoseidonClient implements ClientModInitializer {

    // 自定义按键分类
    private static final KeyMapping.Category MOD_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(PoseidonMod.MOD_ID, "category"));

    // 风暴召唤（雨天）按键 — 默认 G 键
    private static KeyMapping rainKey;
    // 引雷按键 — 默认 R 键
    private static KeyMapping lightningKey;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(PoseidonMod.PEGASUS, HorseRenderer::new);

        ItemTintSources.ID_MAPPER.put(
                Identifier.fromNamespaceAndPath(PoseidonMod.MOD_ID, "weather_tint"),
                PoseidonArmorTintSource.MAP_CODEC
        );

        // ===== 注册按键 =====
        rainKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.PoseidonMod.storm_rain",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_G,
                MOD_CATEGORY
        ));
        lightningKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.PoseidonMod.storm_lightning",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_R,
                MOD_CATEGORY
        ));

        // ===== 每 tick 检测按键 =====
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Player player = client.player;
            if (player == null) return;

            // 雨天键
            while (rainKey.consumeClick()) {
                if (!checkPoseidonWithTrident(player)) continue;
                ClientPlayNetworking.send(new StormRainPayload());
            }

            // 引雷键
            while (lightningKey.consumeClick()) {
                if (!checkPoseidonWithTrident(player)) continue;
                ClientPlayNetworking.send(new StormLightningPayload());
            }
        });
    }

    /** 检查：手持三叉戟 + 是海神（穿4件甲 + 有成就） */
    private static boolean checkPoseidonWithTrident(Player player) {
        boolean holdingTrident = player.getMainHandItem().is(Items.TRIDENT)
                || player.getOffhandItem().is(Items.TRIDENT);
        if (!holdingTrident) return false;
        return PoseidonMod.isPoseidonProtected(player);
    }
}
