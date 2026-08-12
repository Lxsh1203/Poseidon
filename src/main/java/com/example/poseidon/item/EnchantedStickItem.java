package com.example.poseidon.item;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/**
 * 附魔木棍：26.2 中剑不再是 SwordItem 类，
 * 而是普通 Item + Item.Properties.sword(ToolMaterial, attackDamage, attackSpeed)。
 *
 * 功能：右键方块时催熟作物（等同骨粉，但不消耗物品）。
 * 实现：直接复用原版 BoneMealItem.growCrop 静态方法，
 *      它内部已处理作物/树苗/草地等所有可骨粉方块的判断 + 粒子效果。
 */
public class EnchantedStickItem extends Item {
    // 26.2 要求 Item 构造时就知道自己的 id（用于生成翻译键），
    // 所以 Properties 必须在外部用 setId(ResourceKey) 配好后传入。
    public EnchantedStickItem(Properties properties) {
        super(properties);
    }

    /**
     * 返回 true 表示物品"已附魔"，游戏会叠加附魔光效贴图。
     */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    /**
     * 右键方块时的回调：催熟作物（不消耗物品）。
     * 直接复用原版 BoneMealItem.growCrop，行为和骨粉完全一致，
     * 但不 shrink 物品堆栈，所以是"无限骨粉"。
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        // growCrop 内部会判断方块是否可骨粉，并触发生长 + 粒子。
        // 它返回 true 表示成功催熟，false 表示该方块不接受骨粉。
        boolean success = BoneMealItem.growCrop(
                context.getItemInHand(),
                context.getLevel(),
                context.getClickedPos()
        );

        if (success) {
            // 不消耗物品（不做 shrink），只返回成功。
            // 26.2 InteractionResult 改为接口：SUCCESS_SERVER 表示服务端执行成功，
            // 客户端会自动播放 swing 动画；growCrop 内部已处理 isClient 判断。
            return InteractionResult.SUCCESS_SERVER;
        }

        // 不可骨粉的方块：走原版逻辑（让玩家正常放置方块等）
        return super.useOn(context);
    }
}
