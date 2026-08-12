package com.example.poseidon.mixin;

import com.example.poseidon.PoseidonMod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 注入 TargetGoal（所有目标选择 Goal 的基类）。
 *
 * 只拦截一种情况：水生生物的目标是"海神玩家且穿着 4 件海神甲"→ cancel
 * 其他所有情况一律放行，不做任何日志输出，不产生性能开销。
 *
 * 海神判定：isPoseidonProtected = isPoseidon(缓存/成就) AND isWearingPoseidonGear(穿4件甲)
 */
@Mixin(TargetGoal.class)
public abstract class PoseidonTrackTargetGoalMixin {

    private static final Logger LOG = LoggerFactory.getLogger("PoseidonGoal");

    @Shadow
    @Final
    protected Mob mob;

    @Shadow
    protected LivingEntity targetMob;

    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    protected void poseidon_onStartTracking(CallbackInfo ci) {
        // 非水生生物 → 不干预
        if (!PoseidonMod.isWaterCreature(this.mob)) return;

        // 友军协助期 → 不干预（让水生生物帮海神打敌人）
        if (PoseidonMod.isInAllyAssistWindow(this.mob)) return;

        // 目标是海神玩家（身份+穿甲双判定）→ 拦截
        if (this.targetMob instanceof Player player && PoseidonMod.isPoseidonProtected(player)) {
            LOG.info("[海神] {} 拦截对海神 {} 的仇恨", this.mob.getType().toShortString(), player.getName().getString());
            ci.cancel();
        }

        // 其余全部放行：普通玩家、陨落海神、怪物、动物、null → 不做任何事
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    protected void poseidon_onCanContinue(CallbackInfoReturnable<Boolean> cir) {
        if (!PoseidonMod.isWaterCreature(this.mob)) return;
        if (PoseidonMod.isInAllyAssistWindow(this.mob)) return;
        if (this.targetMob instanceof Player player && PoseidonMod.isPoseidonProtected(player)) {
            cir.setReturnValue(false);
        }
        // 非海神目标 → 不干预，走原版逻辑
    }
}
