package com.example.poseidon.entity;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 飞马（Pegasus）：
 * 1. 继承原版 Horse，保持马的属性、繁殖逻辑、动画/模型
 * 2. 无需驯服：构造即 setTamed(true) + 强制重写 isTamed()
 * 3. 无需鞍：通过重写获取控制乘客的逻辑，即使没鞍也能控制
 * 4. 可以飞：重写 travel() 处理 Y 轴 + 禁重力 + 禁摔落伤害
 */
public class PegasusEntity extends Horse {
    public PegasusEntity(EntityType<? extends Horse> entityType, Level level) {
        super(entityType, level);
        this.setTamed(true);
    }

    /** 永远已驯服，避免 NBT 读回后状态变未驯服。 */
    @Override
    public boolean isTamed() {
        return true;
    }

    /**
     * 右键交互：喂食优先 → 否则直接骑。
     */
    @Override
    public InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.isEmpty()) {
            // 先走父类的交互逻辑（包含喂食、装备等）
            InteractionResult superResult = super.mobInteract(player, hand);
            if (superResult != InteractionResult.PASS && superResult != InteractionResult.FAIL) {
                return superResult;
            }
        }
        // 如果父类没有处理成功，且没有骑手，则直接骑上去
        if (!this.level().isClientSide() && !this.isVehicle()) {
            player.startRiding(this);
            return InteractionResult.SUCCESS_SERVER;
        }
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /**
     * 返回能控制此马的乘客。
     * 原版马要求 hasSaddle() 才能返回控制乘客，
     * 我们绕过鞍的检查，只要有骑手就返回骑手作为控制者。
     */
    @Override
    public Player getControllingPassenger() {
        if (this.isVehicle() && this.getFirstPassenger() instanceof Player player) {
            return player;
        }
        return null;
    }

    /**
     * 飞行实现：
     * - 有骑手时 → 骑手按"跳跃键"（空格）上升，否则缓慢下沉；
     * - 关闭真实重力，不让马自己往下掉；
     * - 骑手使用原版 WASD 控制水平方向，super.travel 会处理。
     */
    @Override
    public void travel(Vec3 travelVector) {
        if (this.getControllingPassenger() instanceof Player rider) {
            boolean wantsUp = rider.isJumping();
            if (wantsUp) {
                this.setDeltaMovement(this.getDeltaMovement().x, 0.22, this.getDeltaMovement().z);
            } else {
                Vec3 dm = this.getDeltaMovement();
                this.setDeltaMovement(dm.x, Math.max(dm.y - 0.05, -0.5), dm.z);
            }
            this.setNoGravity(true);
            super.travel(travelVector);
            // super.travel 可能覆写 Y，如果要上升则再确保一次
            if (wantsUp) {
                this.setDeltaMovement(this.getDeltaMovement().x, 0.22, this.getDeltaMovement().z);
            }
            return;
        }
        // 无骑手 → 恢复重力，按普通马走动
        this.setNoGravity(false);
        super.travel(travelVector);
    }

    /** 不会摔死。 */
    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }
}
