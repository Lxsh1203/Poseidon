package com.example.poseidon.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 附魔面包物品类。
 * 真正的"食用属性 + 附魔效果"通过 Item.Properties.food(...) 在 PoseidonMod 注册时注入。
 */
public class EnchantedBreadItem extends Item {
    public EnchantedBreadItem(Properties properties) {
        super(properties);
    }

    /**
     * 返回 true 表示强制叠加附魔光效（与附魔金苹果一样），
     * 即使物品没有任何附魔属性也会显示紫色闪烁层。
     */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
