package com.example.amod.item;

import net.minecraft.world.item.Item;

/**
 * 天气头盔自定义物品类（占位用，实际颜色逻辑通过 PlayerTickEvents 事件在 AMod 中全局处理）
 */
public class WeatherHelmetItem extends Item {
    public WeatherHelmetItem(Properties properties) {
        super(properties);
    }
}
