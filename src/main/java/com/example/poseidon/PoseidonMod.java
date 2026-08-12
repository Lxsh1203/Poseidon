package com.example.poseidon;

import com.example.poseidon.entity.PegasusEntity;
import com.example.poseidon.item.EnchantedBreadItem;
import com.example.poseidon.item.EnchantedStickItem;
import com.example.poseidon.item.PoseidonArmorItem;
import com.example.poseidon.network.StormLightningPayload;
import com.example.poseidon.network.StormRainPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.phys.AABB;

public class PoseidonMod implements ModInitializer {
    public static final String MOD_ID = "poseidon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Item ENCHANTED_STICK;
    public static Item ENCHANTED_BREAD;
    public static Item PEGASUS_SPAWN_EGG;
    public static Item WEATHER_HELMET;
    public static Item WEATHER_CHESTPLATE;
    public static Item WEATHER_LEGGINGS;
    public static Item WEATHER_BOOTS;
    public static EntityType<PegasusEntity> PEGASUS;
    // 海神（poseidon_return 成就拥有者）的 UUID 缓存，避免每 tick 查成就
    public static final Set<UUID> POSEIDON_PLAYERS = new HashSet<>();
    // 已陨落的海神：获得过 poseidon_return 但已死亡，余生不再是海神（服务器重启后重置）
    //   注：成就本身不撤销，但逻辑上 isPoseidon 与 Join 缓存都会忽略 FALLEN 里的 UUID
    //   这样海神死亡 → 立即解除"海神存在合成锁定" → 其他玩家可以继续合成
    public static final Set<UUID> POSEIDON_FALLEN = new HashSet<>();
    // 陨落玩家已"斩过神"的资格标记：陨落状态中杀过一次海神后加入，集齐装备时消费该标记才算复位
    //   不在其中的陨落玩家，即使集齐装备也不能复位（符合"需斩神方可复位"的语义）
    public static final Set<UUID> POSEIDON_SLAIN_ELIGIBLE = new HashSet<>();
    // 复位次数：UUID -> 成功"集齐装备并同时有SLAIN_ELIGIBLE资格"的次数（1..5 对应 5 个成就，≥6 不再给新成就）
    //   触发时机：集齐装备那一刻（而非杀海神那一刻）；服务器重启后重置
    public static final Map<UUID, Integer> POSEIDON_RESET_COUNT = new java.util.HashMap<>();
    // 海神的攻击目标（海神 UUID -> 目标 LivingEntity UUID），节流用：5 秒内不重复指派
    public static final Map<UUID, UUID> POSEIDON_TARGETS = new java.util.HashMap<>();
    public static final Map<UUID, Long> POSEIDON_TARGETS_COOLDOWN = new java.util.HashMap<>();
    // 水生友军协助期：Mob UUID -> 到期 ms，30 秒内 Mixin 不拦截其"攻击非海神目标"，保证协助攻击稳定
    public static final Map<UUID, Long> WATER_ALLY_UNTIL = new java.util.concurrent.ConcurrentHashMap<>();
    // 风暴召唤冷却：海神 UUID -> 可再次使用的 gameTime（雨天冷却 1 游戏日 = 24000 tick）
    public static final Map<UUID, Long> STORM_RAIN_COOLDOWN = new java.util.HashMap<>();
    // 引雷冷却：海神 UUID -> 可再次使用的 gameTime（引雷冷却 60 tick = 3 秒）
    public static final Map<UUID, Long> STORM_LIGHTNING_COOLDOWN = new java.util.HashMap<>();

    @Override
    public void onInitialize() {
        // ===== 0. 注册网络包编解码器（26.2 Fabric API 方式） =====
        PayloadTypeRegistry.serverboundPlay().register(StormRainPayload.TYPE, StormRainPayload.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(StormLightningPayload.TYPE, StormLightningPayload.STREAM_CODEC);

        // ===== 1. 附魔木棍 =====
        Identifier stickId = Identifier.fromNamespaceAndPath(MOD_ID, "enchanted_stick");
        ResourceKey<Item> stickKey = ResourceKey.create(Registries.ITEM, stickId);
        Item.Properties stickProps = new Item.Properties()
                .setId(stickKey)
                .sword(ToolMaterial.WOOD, 3, -2.4f);
        ENCHANTED_STICK = new EnchantedStickItem(stickProps);
        Registry.register(BuiltInRegistries.ITEM, stickKey, ENCHANTED_STICK);

        // ===== 2. 附魔面包 =====
        FoodProperties breadFood = new FoodProperties.Builder()
                .nutrition(5)
                .saturationModifier(1.0f)
                .build();
        Consumable breadConsumable = Consumables.defaultFood()
                .onConsume(new ApplyStatusEffectsConsumeEffect(
                        new MobEffectInstance(MobEffects.SPEED, 8 * 20, 1), 1.0f))
                .onConsume(new ApplyStatusEffectsConsumeEffect(
                        new MobEffectInstance(MobEffects.STRENGTH, 8 * 20, 0), 1.0f))
                .build();
        Identifier breadId = Identifier.fromNamespaceAndPath(MOD_ID, "enchanted_bread");
        ResourceKey<Item> breadKey = ResourceKey.create(Registries.ITEM, breadId);
        Item.Properties breadProps = new Item.Properties()
                .setId(breadKey)
                .food(breadFood, breadConsumable);
        ENCHANTED_BREAD = new EnchantedBreadItem(breadProps);
        Registry.register(BuiltInRegistries.ITEM, breadKey, ENCHANTED_BREAD);

        // ===== 3. 飞马实体 Pegasus =====
        Identifier entityId = Identifier.fromNamespaceAndPath(MOD_ID, "pegasus");
        ResourceKey<EntityType<?>> entityResourceKey = ResourceKey.create(Registries.ENTITY_TYPE, entityId);

        // 26.2 直接使用原版 EntityType.Builder（Minecraft 已去混淆）
        EntityType.Builder<PegasusEntity> entityBuilder = EntityType.Builder.of(PegasusEntity::new, MobCategory.CREATURE)
                .sized(1.3964844F, 1.6F)
                .fireImmune();
        PEGASUS = entityBuilder.build(entityResourceKey);
        Holder<EntityType<PegasusEntity>> pegasusHolder =
                Registry.registerForHolder(BuiltInRegistries.ENTITY_TYPE, entityResourceKey, PEGASUS);

        // 注册默认属性：马的基础三属性（HP / 跳力 / 移速）
        FabricDefaultAttributeRegistry.register(PEGASUS, AbstractHorse.createBaseHorseAttributes());

        // ===== 4. 飞马刷怪蛋（26.2 新写法）=====
        //   颜色/实体绑定不再是构造参数，而是把 "ENTITY_DATA" 组件写进 Properties：
        //   TypedEntityData.of(EntityType<?>, CompoundTag)   ← 注意：第一个参数是 EntityType，不是 Holder！
        Identifier eggId = Identifier.fromNamespaceAndPath(MOD_ID, "pegasus_spawn_egg");
        ResourceKey<Item> eggKey = ResourceKey.create(Registries.ITEM, eggId);

        // 注意：DataComponents.ENTITY_DATA 的泛型是 TypedEntityData<EntityType<?>>
        // 26.2 SpawnEggItem 内部直接把第一个参数 cast 成 EntityType，所以必须传 PEGASUS 本身，不能传 Holder！
        @SuppressWarnings({"unchecked", "rawtypes"})
        TypedEntityData<EntityType<?>> eggEntityData = (TypedEntityData) TypedEntityData.of(PEGASUS, new CompoundTag());

        Item.Properties eggProps = new Item.Properties()
                .setId(eggKey)
                .component(DataComponents.ENTITY_DATA, eggEntityData);

        PEGASUS_SPAWN_EGG = new SpawnEggItem(eggProps);
        Registry.register(BuiltInRegistries.ITEM, eggKey, PEGASUS_SPAWN_EGG);

        // ===== 4.5 海神头盔（遇水/雨触发海神形态）=====
        // 黑色形态：钻石头盔数值
        // 蓝色形态（水/雨里）：下界合金数值 + 抗性提升 II + 生命恢复 I
        ResourceKey<EquipmentAsset> weatherAssetKey = ResourceKey.create(
                EquipmentAssets.ROOT_ID,
                Identifier.fromNamespaceAndPath(MOD_ID, "weather")
        );
        TagKey<Item> repairsWeatherArmor = TagKey.create(
                BuiltInRegistries.ITEM.key(),
                Identifier.fromNamespaceAndPath(MOD_ID, "repairs_weather_armor")
        );
        // 海神盔甲数据：耐久 22977（23 × 999 倍）、头 3 胸 8 腿 6 鞋 3、附魔能力 10、装备音 DIAMOND、韧性 2、击退抗性 0
        ArmorMaterial weatherMat = new ArmorMaterial(
                22977,
                Map.of(
                        ArmorType.HELMET, 3,
                        ArmorType.CHESTPLATE, 8,
                        ArmorType.LEGGINGS, 6,
                        ArmorType.BOOTS, 3
                ),
                10,
                SoundEvents.ARMOR_EQUIP_DIAMOND,
                2.0F,
                0.0F,
                repairsWeatherArmor,
                weatherAssetKey
        );

        Identifier helmetId = Identifier.fromNamespaceAndPath(MOD_ID, "weather_helmet");
        ResourceKey<Item> helmetKey = ResourceKey.create(Registries.ITEM, helmetId);
        Item.Properties helmetProps = new Item.Properties()
                .setId(helmetKey)
                .stacksTo(1)
                .rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                .humanoidArmor(weatherMat, ArmorType.HELMET)
                .durability(ArmorType.HELMET.getDurability(22977));
        WEATHER_HELMET = new PoseidonArmorItem(helmetProps);
        Registry.register(BuiltInRegistries.ITEM, helmetKey, WEATHER_HELMET);

        // 胸甲
        Identifier chestId = Identifier.fromNamespaceAndPath(MOD_ID, "weather_chestplate");
        ResourceKey<Item> chestKey = ResourceKey.create(Registries.ITEM, chestId);
        Item.Properties chestProps = new Item.Properties()
                .setId(chestKey)
                .stacksTo(1)
                .rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                .humanoidArmor(weatherMat, ArmorType.CHESTPLATE)
                .durability(ArmorType.CHESTPLATE.getDurability(22977))
                .component(DataComponents.GLIDER, Unit.INSTANCE);
        WEATHER_CHESTPLATE = new PoseidonArmorItem(chestProps);
        Registry.register(BuiltInRegistries.ITEM, chestKey, WEATHER_CHESTPLATE);

        // 护腿
        Identifier legsId = Identifier.fromNamespaceAndPath(MOD_ID, "weather_leggings");
        ResourceKey<Item> legsKey = ResourceKey.create(Registries.ITEM, legsId);
        Item.Properties legsProps = new Item.Properties()
                .setId(legsKey)
                .stacksTo(1)
                .rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                .humanoidArmor(weatherMat, ArmorType.LEGGINGS)
                .durability(ArmorType.LEGGINGS.getDurability(22977));
        WEATHER_LEGGINGS = new PoseidonArmorItem(legsProps);
        Registry.register(BuiltInRegistries.ITEM, legsKey, WEATHER_LEGGINGS);

        // 靴子
        Identifier bootsId = Identifier.fromNamespaceAndPath(MOD_ID, "weather_boots");
        ResourceKey<Item> bootsKey = ResourceKey.create(Registries.ITEM, bootsId);
        Item.Properties bootsProps = new Item.Properties()
                .setId(bootsKey)
                .stacksTo(1)
                .rarity(net.minecraft.world.item.Rarity.UNCOMMON)
                .humanoidArmor(weatherMat, ArmorType.BOOTS)
                .durability(ArmorType.BOOTS.getDurability(22977));
        WEATHER_BOOTS = new PoseidonArmorItem(bootsProps);
        Registry.register(BuiltInRegistries.ITEM, bootsKey, WEATHER_BOOTS);

        // ===== 5. 创建 PoseidonMod 自定义创造标签页 =====
        ResourceKey<CreativeModeTab> poseidonTabKey = ResourceKey.create(
                Registries.CREATIVE_MODE_TAB,
                Identifier.fromNamespaceAndPath(MOD_ID, "creative_tab")
        );
        CreativeModeTab poseidonTab = FabricCreativeModeTab.builder()
                .icon(() -> new ItemStack(ENCHANTED_STICK))
                .title(Component.translatable("creativeTab.PoseidonMod"))
                .displayItems((params, output) -> {
                    output.accept(ENCHANTED_STICK);
                    output.accept(ENCHANTED_BREAD);
                    output.accept(PEGASUS_SPAWN_EGG);
                    output.accept(WEATHER_HELMET);
                    output.accept(WEATHER_CHESTPLATE);
                    output.accept(WEATHER_LEGGINGS);
                    output.accept(WEATHER_BOOTS);
                })
                .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, poseidonTabKey, poseidonTab);

        // ===== 6. 幻翼膜转化飞马 =====
        // 手持幻翼膜右键普通马 → 1/3 概率转化为飞马（类似驯服：有概率失败）
        UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            // 只处理普通马（排除已是飞马）
            if (!(entity instanceof Horse) || entity instanceof PegasusEntity) {
                return InteractionResult.PASS;
            }
            // 必须手持幻翼膜
            ItemStack stack = player.getItemInHand(hand);
            if (!stack.is(Items.PHANTOM_MEMBRANE)) {
                return InteractionResult.PASS;
            }
            // 客户端直接返回 SUCCESS，让服务端处理
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            Horse horse = (Horse) entity;
            // 消耗幻翼膜（创造模式不消耗）
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            // 1/3 概率成功
            if (horse.getRandom().nextInt(3) == 0) {
                // 成功：转化为飞马
                double x = horse.getX(), y = horse.getY(), z = horse.getZ();
                float yRot = horse.getYRot(), xRot = horse.getXRot();
                float health = horse.getHealth();
                int age = horse.getAge();
                horse.discard();
                PegasusEntity pegasus = new PegasusEntity(PEGASUS, level);
                pegasus.setPos(x, y, z);
                pegasus.setYRot(yRot);
                pegasus.setXRot(xRot);
                pegasus.setHealth(health);
                pegasus.setAge(age);
                level.addFreshEntity(pegasus);
                // 爱心粒子
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.HEART, x, y + 1, z, 5, 0.5, 0.5, 0.5, 0.0);
                }
            } else {
                // 失败：烟雾粒子
                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.SMOKE, horse.getX(), horse.getY() + 1, horse.getZ(), 5, 0.5, 0.5, 0.5, 0.0);
                }
            }
            return InteractionResult.SUCCESS_SERVER;
        });

        // ===== 7. 海神头盔：颜色同步 + 海神形态属性/效果 =====
        // 颜色：水/雨里变蓝（激流条件），否则黑色
        // 属性：水/雨里按下界合金（韧性 +1、击退抗性 +0.1）+ 抗性提升 II + 生命恢复 I
        Identifier toughnessBoostId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_toughness");
        Identifier kbBoostId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_kb_resist");
        // 4件装备各自的最大生命 +6 modifier ID
        Identifier hpHelmetId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_hp_helmet");
        Identifier hpChestId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_hp_chest");
        Identifier hpLegsId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_hp_legs");
        Identifier hpBootsId = Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_hp_boots");
        // 海神存在时 → 非海神玩家无法持有海神装备/三叉戟（每 20 tick 扫描一次）
        //   覆盖合成、give、拾取掉落物等所有获得方式，比仅合成锁更彻底
        final Map<UUID, Long> lastWarnMap = new java.util.HashMap<>();
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            for (Player player : level.players()) {
                boolean poseidonExists = hasAnyPoseidon();
                boolean isPoseidonSelf = isPoseidon(player);
                if (poseidonExists && !isPoseidonSelf && (player.level().getGameTime() % 20 == 0)) {
                    boolean took = stripPoseidonItems(player);
                    if (took) {
                        long now = System.currentTimeMillis();
                        Long last = lastWarnMap.get(player.getUUID());
                        if (last == null || now - last > 3000) { // 3 秒内不重复刷屏
                            lastWarnMap.put(player.getUUID(), now);
                            player.sendSystemMessage(
                                    net.minecraft.network.chat.Component.literal("[海神] 已有海神降临，海神装备与三叉戟不可持有！"));
                        }
                    }
                }
                // 检查4个盔甲槽位
                ItemStack helmetStack = player.getItemBySlot(EquipmentSlot.HEAD);
                ItemStack chestStack = player.getItemBySlot(EquipmentSlot.CHEST);
                ItemStack legsStack = player.getItemBySlot(EquipmentSlot.LEGS);
                ItemStack bootsStack = player.getItemBySlot(EquipmentSlot.FEET);

                boolean wearingHelmet = isWeatherArmor(helmetStack, WEATHER_HELMET);
                boolean wearingChest = isWeatherArmor(chestStack, WEATHER_CHESTPLATE);
                boolean wearingLegs = isWeatherArmor(legsStack, WEATHER_LEGGINGS);
                boolean wearingBoots = isWeatherArmor(bootsStack, WEATHER_BOOTS);
                boolean wearingAny = wearingHelmet || wearingChest || wearingLegs || wearingBoots;

                // 激流触发条件：isInWaterOrRain()（在水里或雨淋到）
                boolean inPoseidonState = wearingAny && player.isInWaterOrRain();

                // --- 颜色组件刷新（4件装备同步变色） ---
                int targetColor = inPoseidonState ? 0x1E90FF : 0x101018;
                updateDyeColor(helmetStack, targetColor);
                updateDyeColor(chestStack, targetColor);
                updateDyeColor(legsStack, targetColor);
                updateDyeColor(bootsStack, targetColor);

                // --- 最大生命 +6/件（穿戴时添加，脱下时移除） ---
                AttributeInstance maxHpAttr = player.getAttribute(Attributes.MAX_HEALTH);
                if (maxHpAttr != null) {
                    applyHpModifier(maxHpAttr, hpHelmetId, wearingHelmet, 6.0);
                    applyHpModifier(maxHpAttr, hpChestId, wearingChest, 6.0);
                    applyHpModifier(maxHpAttr, hpLegsId, wearingLegs, 6.0);
                    applyHpModifier(maxHpAttr, hpBootsId, wearingBoots, 6.0);
                }

                // --- 下界合金属性：韧性 +1、击退抗性 +0.1 ---
                AttributeInstance toughnessAttr = player.getAttribute(Attributes.ARMOR_TOUGHNESS);
                AttributeInstance kbAttr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                if (toughnessAttr != null) {
                    AttributeModifier old = toughnessAttr.getModifier(toughnessBoostId);
                    if (inPoseidonState && old == null) {
                        toughnessAttr.addTransientModifier(new AttributeModifier(toughnessBoostId, 1.0, AttributeModifier.Operation.ADD_VALUE));
                    } else if (!inPoseidonState && old != null) {
                        toughnessAttr.removeModifier(toughnessBoostId);
                    }
                }
                if (kbAttr != null) {
                    AttributeModifier old = kbAttr.getModifier(kbBoostId);
                    if (inPoseidonState && old == null) {
                        kbAttr.addTransientModifier(new AttributeModifier(kbBoostId, 0.1, AttributeModifier.Operation.ADD_VALUE));
                    } else if (!inPoseidonState && old != null) {
                        kbAttr.removeModifier(kbBoostId);
                    }
                }

                // --- 药水效果：抗性提升 II、生命恢复 I、海豚的恩惠、迅捷 II、力量 III、水肺 I ---
                if (inPoseidonState) {
                    MobEffectInstance curResist = player.getEffect(MobEffects.RESISTANCE);
                    MobEffectInstance curRegen = player.getEffect(MobEffects.REGENERATION);
                    MobEffectInstance curDolphin = player.getEffect(MobEffects.DOLPHINS_GRACE);
                    MobEffectInstance curSpeed = player.getEffect(MobEffects.SPEED);
                    MobEffectInstance curStrength = player.getEffect(MobEffects.STRENGTH);
                    MobEffectInstance curWaterBreath = player.getEffect(MobEffects.WATER_BREATHING);
                    if (curResist == null || curResist.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 1, false, true, true));
                    }
                    if (curRegen == null || curRegen.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, false, true, true));
                    }
                    if (curDolphin == null || curDolphin.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 100, 0, false, true, true));
                    }
                    if (curSpeed == null || curSpeed.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, false, true, true));
                    }
                    if (curStrength == null || curStrength.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 2, false, true, true));
                    }
                    if (curWaterBreath == null || curWaterBreath.getDuration() < 40) {
                        player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 100, 0, false, true, true));
                    }
                }

                // --- 成就（按穿戴数量颁发）+ 三叉戟动态附魔 + 绑定诅咒 ---
                int armorCount = (wearingHelmet ? 1 : 0) + (wearingChest ? 1 : 0) + (wearingLegs ? 1 : 0) + (wearingBoots ? 1 : 0);
                boolean wearingFullSet = armorCount == 4;

                // 给身上穿的海神装备永久加绑定诅咒
                if (wearingHelmet) applyBindingCurse(player, helmetStack);
                if (wearingChest) applyBindingCurse(player, chestStack);
                if (wearingLegs) applyBindingCurse(player, legsStack);
                if (wearingBoots) applyBindingCurse(player, bootsStack);

                // 三叉戟动态附魔：全套 + 手持才加附魔，背包中其他三叉戟移除附魔
                // 激流和忠诚互斥：水里/雨里给激流（冲刺），陆地给忠诚（可投掷返回）
                ItemStack mainHand = player.getMainHandItem();
                ItemStack offHand = player.getOffhandItem();
                boolean hasTrident = mainHand.is(Items.TRIDENT) || offHand.is(Items.TRIDENT);
                if (wearingFullSet) {
                    boolean inWater = player.isInWaterOrRain();
                    if (mainHand.is(Items.TRIDENT)) applyTridentEnchantments(player, mainHand, inWater);
                    if (offHand.is(Items.TRIDENT)) applyTridentEnchantments(player, offHand, inWater);
                    // 扫描背包：非主/副手的三叉戟移除动态附魔
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack s = player.getInventory().getItem(i);
                        if (s.is(Items.TRIDENT) && s != mainHand && s != offHand) {
                            removeTridentEnchantments(player, s);
                        }
                    }
                } else {
                    // 非全套：清除所有（主/副手/背包）三叉戟的动态附魔
                    if (mainHand.is(Items.TRIDENT)) removeTridentEnchantments(player, mainHand);
                    if (offHand.is(Items.TRIDENT)) removeTridentEnchantments(player, offHand);
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack s = player.getInventory().getItem(i);
                        if (s.is(Items.TRIDENT) && s != mainHand && s != offHand) {
                            removeTridentEnchantments(player, s);
                        }
                    }
                }

                // 颁发成就 + 海神/复位判定
                if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
                    if (armorCount >= 1) awardAdvancement(serverLevel, serverPlayer, "poseidon_start");
                    if (armorCount >= 2) awardAdvancement(serverLevel, serverPlayer, "poseidon_two");
                    if (armorCount >= 3) awardAdvancement(serverLevel, serverPlayer, "poseidon_three");
                    if (armorCount >= 4) awardAdvancement(serverLevel, serverPlayer, "poseidon_almost");
                    if (armorCount >= 4 && hasTrident) {
                        UUID pid = serverPlayer.getUUID();
                        // 首次集齐 → 颁发 poseidon_return 成就（成就永久保留，陨落也不撤销）
                        if (!hasPoseidonAdvancement(serverPlayer)) {
                            awardAdvancement(serverLevel, serverPlayer, "poseidon_return");
                        }
                        // 已有成就（或刚颁发完）且缓存中没有身份 → 尝试登入/复位
                        if (hasPoseidonAdvancement(serverPlayer) && !POSEIDON_PLAYERS.contains(pid)) {
                            if (!POSEIDON_FALLEN.contains(pid)) {
                                // 情况1：从未陨落过 → 直接成神（首次登顶）
                                POSEIDON_PLAYERS.add(pid);
                                LOGGER.info("[海神] {} 登临海神之位！当前海神数: {}",
                                        serverPlayer.getName().getString(), POSEIDON_PLAYERS.size());
                            } else {
                                // 情况2：陨落过 + 集齐装备 → 直接复位成神
                                //   （不再要求"必须斩神"：若海神是被监守者/怪物击杀，则无斩神者，
                                //    此时陨落玩家靠自己集齐装备也应能复位）
                                POSEIDON_SLAIN_ELIGIBLE.remove(pid); // 消费可能存在的残余资格
                                POSEIDON_FALLEN.remove(pid);         // 洗脱陨落标记
                                int cur = POSEIDON_RESET_COUNT.getOrDefault(pid, 0) + 1;
                                POSEIDON_RESET_COUNT.put(pid, cur);
                                POSEIDON_PLAYERS.add(pid);           // 重新成神
                                String resetAchvId = switch (cur) {
                                    case 1 -> "poseidon_reset_1";
                                    case 2 -> "poseidon_reset_2";
                                    case 3 -> "poseidon_reset_3";
                                    case 4 -> "poseidon_reset_4";
                                    case 5 -> "poseidon_reset_5";
                                    default -> null;
                                };
                                LOGGER.info("[海神] {} 复位成功并登临！本次是第 {} 次复位，颁发成就: {}。当前海神数: {}",
                                        serverPlayer.getName().getString(), cur, resetAchvId, POSEIDON_PLAYERS.size());
                                if (resetAchvId != null) awardAdvancement(serverLevel, serverPlayer, resetAchvId);
                            }
                        }
                    }
                }
            }
        });

        // ===== 9. 海神成就触发：陨落（海神被击杀） + 斩神（击杀海神） =====
        // 9.1 AFTER_DEATH：检测死亡的玩家是否是海神，是则颁发"陨落"成就
        //     同时：从 POSEIDON_PLAYERS 缓存移除、加入 POSEIDON_FALLEN（余生不再是海神）
        //         → 达到"海神一死，其他玩家立刻恢复合成权限"的效果
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer deadPlayer)) return;
            if (!isPoseidon(deadPlayer)) return;
            UUID pid = deadPlayer.getUUID();
            POSEIDON_PLAYERS.remove(pid);
            POSEIDON_FALLEN.add(pid);
            POSEIDON_TARGETS.remove(pid);
            POSEIDON_TARGETS_COOLDOWN.remove(pid);
            LOGGER.info("[海神] {} 陨落！FALLEN 标记已添加，合成锁解除。剩余海神数: {}",
                    deadPlayer.getName().getString(), POSEIDON_PLAYERS.size());
            if (deadPlayer.level() instanceof ServerLevel sl) {
                awardAdvancement(sl, deadPlayer, "poseidon_fallen");
            }
        });

        // 9.2 AfterKilledOtherEntity：lambda 参数 (level, killerEntity, killedEntity, damageSource)
        //     若击杀者是玩家且死者是海神玩家 → 颁发"斩神"成就给击杀者
        //     注意：复位不再要求"斩神资格"（因为海神也可能被监守者这类怪物击杀，此时不存在斩神者）。
        //          陨落玩家只要集齐装备就能在 tick 中直接复位，不必先杀现任海神。
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, attacker, killedEntity, damageSource) -> {
            if (!(attacker instanceof ServerPlayer killerPlayer)) return;
            if (!(killedEntity instanceof Player killedPlayer)) return;
            if (killerPlayer == killedPlayer) return;
            if (!isPoseidon(killedPlayer)) return;
            // 仅颁发"斩神"成就（荣誉性质），不做任何身份/资格改动
            awardAdvancement(level, killerPlayer, "poseidon_slayer");
            LOGGER.info("[海神] {} 斩神成功（击杀 {}），已颁发斩神成就。",
                    killerPlayer.getName().getString(),
                    killedPlayer.getName().getString());
        });

        // ===== 9.5 三叉戟掉落保护：海神丢弃三叉戟时，如果身上没有多余三叉戟，摧毁掉落物并还给玩家 =====
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof ItemEntity itemEntity)) return;
            if (world.isClientSide()) return;
            ItemStack stack = itemEntity.getItem();
            if (!stack.is(Items.TRIDENT)) return;

            Entity owner = itemEntity.getOwner();
            if (!(owner instanceof Player player)) return;
            if (!isPoseidon(player)) return;

            // 检查海神身上还有没有三叉戟（掉落物已经生成，所以背包里的是"剩余"的）
            int remaining = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(Items.TRIDENT)) remaining += s.getCount();
            }

            if (remaining <= 0) {
                // 最后一把被丢了，摧毁掉落物并还给玩家
                itemEntity.discard();
                player.getInventory().add(stack.copy());
                LOGGER.info("[海神] 拦截三叉戟丢弃，已还给 {}", player.getName().getString());
            }
        });

        // ===== 10. 海神保护机制 =====
        // 10.1 海神不能伤害水生生物（ALLOW_DAMAGE：海神攻击水生生物时取消伤害）
        //      海神身份判断：只看身上穿没穿 4 件海神甲（宽松），不依赖缓存/成就，绝对不会误伤普通玩家
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, damageAmount) -> {
            Entity attacker = source.getEntity();
            if (!(attacker instanceof Player player)) return true;
            if (!isPoseidonProtected(player)) return true;
            if (isWaterCreature(target)) return false;
            return true;
        });

        // 10.2 水生生物不攻击海神（兜底：Mixin 已从源头拦截选目标，这里防止漏网之鱼）
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, damageAmount) -> {
            if (!(target instanceof Player player)) return true;
            if (!isPoseidonProtected(player)) return true;
            Entity attacker = source.getEntity();
            if (isWaterCreature(attacker)) {
                if (attacker instanceof Mob mob) {
                    if (mob.getTarget() == player) mob.setTarget(null);
                    mob.setAggressive(false);
                    mob.setLastHurtByMob(null);
                }
                return false;
            }
            return true;
        });

        // 10.3 海神攻击非水生目标 → 附近水生生物协助攻击（召唤群攻，类似狗）
        //     用 AttackEntityCallback，节流 5 秒或目标变化时才重新指派
        AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if (!(target instanceof LivingEntity livingTarget))
                return net.minecraft.world.InteractionResult.PASS;
            if (!isPoseidonProtected(player)) return net.minecraft.world.InteractionResult.PASS;
            if (isWaterCreature(target)) return net.minecraft.world.InteractionResult.PASS;
            UUID pid = player.getUUID();
            UUID tid = target.getUUID();
            long now = System.currentTimeMillis();
            Long last = POSEIDON_TARGETS_COOLDOWN.get(pid);
            UUID curTarget = POSEIDON_TARGETS.get(pid);
            if (curTarget == null || !curTarget.equals(tid) || last == null || now - last > 5000) {
                POSEIDON_TARGETS.put(pid, tid);
                POSEIDON_TARGETS_COOLDOWN.put(pid, now);
                if (world instanceof ServerLevel sl) {
                    summonWaterAllyAssist(player, livingTarget, sl);
                }
            }
            return net.minecraft.world.InteractionResult.PASS;
        });

        // 10.4 水生生物每 tick 检查（兜底：Mixin 已经从源头拦截选目标，
        //      这里防止极少数通过 Brain/其他途径锁定海神的漏网之鱼）
        //   注：处于「友军协助期」的 Mob 不清理 target（它们在帮海神打敌人）
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                for (Player player : level.players()) {
                    if (!isPoseidonProtected(player)) continue;
                    AABB box = player.getBoundingBox().inflate(64.0);
                    for (Mob mob : level.getEntitiesOfClass(Mob.class, box)) {
                        if (!isWaterCreature(mob)) continue;
                        if (isInAllyAssistWindow(mob)) continue; // 友军协助期：不动它的 target
                        if (mob.getTarget() == player) {
                            mob.setTarget(null);
                            mob.setAggressive(false);
                            mob.setLastHurtByMob(null);
                        }
                    }
                }
            }
        });

        // ===== 11. 海神加入/离开时更新 POSEIDON_PLAYERS 缓存 =====
        ServerPlayerEvents.JOIN.register(player -> {
            UUID pid = player.getUUID();
            if (POSEIDON_FALLEN.contains(pid)) {
                LOGGER.info("[海神] {} 上线但已陨落，不恢复海神身份", player.getName().getString());
                return;
            }
            if (hasPoseidonAdvancement(player)) {
                POSEIDON_PLAYERS.add(pid);
                LOGGER.info("[海神] {} 上线，已恢复海神身份。当前海神数: {}",
                        player.getName().getString(), POSEIDON_PLAYERS.size());
            }
        });
        ServerPlayerEvents.LEAVE.register(player -> {
            UUID pid = player.getUUID();
            POSEIDON_PLAYERS.remove(pid);
            POSEIDON_TARGETS.remove(pid);
            POSEIDON_TARGETS_COOLDOWN.remove(pid);
            // POSEIDON_FALLEN 不移除：玩家离线再上线不能"复活身份"
        });

        // ===== 12. 风暴召唤（雨天）网络包接收器 =====
        // 海神手持三叉戟按 G 键 → 客户端发送 StormRainPayload → 服务端切换天气为雨天
        // 持续 6000 tick（1/4 游戏日），冷却 24000 tick（1 游戏日）
        ServerPlayNetworking.registerGlobalReceiver(StormRainPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            // 双重校验：服务端必须确认玩家仍是海神且手持三叉戟（防止客户端伪造）
            if (!isPoseidonProtected(player)) return;
            boolean holdingTrident = player.getMainHandItem().is(Items.TRIDENT)
                    || player.getOffhandItem().is(Items.TRIDENT);
            if (!holdingTrident) return;

            if (!(player.level() instanceof ServerLevel serverLevel)) return;
            long gameTime = serverLevel.getGameTime();
            UUID pid = player.getUUID();

            // 冷却检查
            Long cooldownUntil = STORM_RAIN_COOLDOWN.get(pid);
            if (cooldownUntil != null && gameTime < cooldownUntil) {
                long remaining = cooldownUntil - gameTime;
                player.sendSystemMessage(Component.literal(
                        "[海神] 风暴召唤冷却中，剩余 " + (remaining / 20) + " 秒"));
                return;
            }

            // 切换为雨天，持续 6000 tick（1/4 游戏日）
            WeatherData weather = serverLevel.getWeatherData();
            weather.setClearWeatherTime(0);
            weather.setRainTime(6000);
            weather.setRaining(true);
            weather.setThunderTime(0);
            weather.setThundering(false);

            // 写入冷却：1 游戏日 = 24000 tick
            STORM_RAIN_COOLDOWN.put(pid, gameTime + 24000);

            // 粒子效果：玩家周围生成雨滴粒子
            serverLevel.sendParticles(ParticleTypes.FALLING_WATER,
                    player.getX(), player.getY() + 2, player.getZ(),
                    30, 3.0, 2.0, 3.0, 0.0);
            // 额外的"风暴"粒子（大型烟尘模拟乌云）
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    player.getX(), player.getY() + 5, player.getZ(),
                    15, 5.0, 1.0, 5.0, 0.02);

            player.sendSystemMessage(Component.literal("[海神] 风暴降临！"));
            LOGGER.info("[海神] {} 召唤风暴（雨天持续 6000 tick）", player.getName().getString());
        });

        // ===== 13. 引雷网络包接收器 =====
        // 海神手持三叉戟按 R 键 → 客户端发送 StormLightningPayload → 服务端在准心位置引雷
        // 生效条件：必须在雨中 或 在水中（呼应海神主题）
        // 仇恨机制：不依赖 LightningBolt.cause（原版链损坏），改为玩家直接 damage() → 仇恨 100% 记在海神身上
        // 水生生物：跳过伤害（友军保护）
        // 冷却：60 tick（3 秒）
        ServerPlayNetworking.registerGlobalReceiver(StormLightningPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!isPoseidonProtected(player)) return;
            boolean holdingTrident = player.getMainHandItem().is(Items.TRIDENT)
                    || player.getOffhandItem().is(Items.TRIDENT);
            if (!holdingTrident) return;

            // —— 生效条件：必须在雨中 或 水中 ——
            if (!(player.level() instanceof ServerLevel serverLevel)) return;
            boolean inRain = serverLevel.isRaining()    // 整个维度在下雨
                    || serverLevel.isRainingAt(player.blockPosition());  // 玩家位置是否在雨里
            boolean inWater = player.isInWater() || player.isInWaterOrRain();
            if (!inRain && !inWater) {
                player.sendSystemMessage(Component.literal("[海神] 引雷只能在雨中或水中使用！"));
                return;
            }

            long gameTime = serverLevel.getGameTime();
            UUID pid = player.getUUID();

            // 冷却检查
            Long cooldownUntil = STORM_LIGHTNING_COOLDOWN.get(pid);
            if (cooldownUntil != null && gameTime < cooldownUntil) {
                return; // 引雷冷却短，不刷屏提示
            }

            // 准心射线检测：从玩家眼睛位置发射 64 格射线
            Vec3 eyePos = player.getEyePosition(1.0F);
            Vec3 lookVec = player.getLookAngle();
            Vec3 endPos = eyePos.add(lookVec.scale(64.0));
            HitResult hitResult = player.level().clip(
                    new net.minecraft.world.level.ClipContext(eyePos, endPos,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, player));

            // 命中点：若射线命中方块用命中点，否则用射线终点
            Vec3 strikePos = hitResult.getType() == HitResult.Type.BLOCK
                    ? hitResult.getLocation()
                    : endPos;

            // —— 步骤 1：生成视觉闪电（不扣血，纯特效）——
            //   setVisualOnly(true) 让 LightningBolt 只播放闪电动画/声音，不调用 damage/fire
            //   这样原版闪电造成的伤害路径被完全切断，仇恨和伤害过滤由我们自己控制
            BuiltInRegistries.ENTITY_TYPE.get(
                    Identifier.fromNamespaceAndPath("minecraft", "lightning_bolt"))
                    .ifPresent(ref -> {
                        EntityType<?> lightningType = ref.value();
                        Entity lightning = lightningType.create(serverLevel, EntitySpawnReason.TRIGGERED);
                        if (lightning instanceof LightningBolt bolt) {
                            bolt.setVisualOnly(true);        // ← 关键：只做视觉，不造成原版伤害
                            bolt.setPos(strikePos.x, strikePos.y, strikePos.z);
                            bolt.setCause(player);           // 仍然设置 cause（用于死亡消息统计）
                            serverLevel.addFreshEntity(bolt);
                        }
                    });

            // —— 步骤 2：由海神玩家直接造成伤害（保证仇恨归属）——
            //   闪电伤害：原版闪电 5 点伤害，给 6 点（三叉戟级）
            //   以 strikePos 为中心 3 格半径范围内的所有 LivingEntity 为目标
            AABB area = new AABB(
                    strikePos.x - 3.0, strikePos.y - 3.0, strikePos.z - 3.0,
                    strikePos.x + 3.0, strikePos.y + 3.0, strikePos.z + 3.0);
            List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, area);
            for (LivingEntity victim : victims) {
                if (victim == player) continue;                  // 不打自己
                if (isWaterCreature(victim)) continue;            // 水生友军保护
                // 1) 伤害：用 damageSources.playerAttack(player)，这样 getEntity() = player → 仇恨链完整
                DamageSource poseidonThunder = player.damageSources().playerAttack(player);
                victim.hurt(poseidonThunder, 6.0F);
                // 2) 额外手动写仇恨（双保险，hurt 内部一般会写，但有些生物需要显式）
                if (victim instanceof Mob mob) {
                    mob.setLastHurtByMob(player);
                    mob.setTarget(player);
                    mob.setAggressive(true);
                }
            }

            // —— 步骤 3：水生友军协助 ——
            //   目标选择：伤害范围内除水生外第一个非海神生物
            LivingEntity assistTarget = victims.stream()
                    .filter(e -> e != player && !isWaterCreature(e))
                    .findFirst()
                    .orElse(null);
            if (assistTarget != null && !isInAllyAssistWindow((assistTarget instanceof Mob m) ? m : null)) {
                summonWaterAllyAssist(player, assistTarget, serverLevel);
            }

            // 粒子效果：命中点生成电火花粒子
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    strikePos.x, strikePos.y, strikePos.z,
                    20, 0.5, 1.0, 0.5, 0.1);
            // 额外的爆炸闪光粒子
            serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                    strikePos.x, strikePos.y + 1, strikePos.z,
                    5, 0.5, 0.5, 0.5, 0.0);

            // 写入冷却：60 tick = 3 秒
            STORM_LIGHTNING_COOLDOWN.put(pid, gameTime + 60);

            LOGGER.info("[海神] {} 在准心位置引雷 (inRain={}, inWater={}, victims={})",
                    player.getName().getString(), inRain, inWater, victims.size() - 1);
        });

        LOGGER.info("[PoseidonMod] 已注册实体：{}", entityId);
        LOGGER.info("[PoseidonMod] 正在初始化 PoseidonMod");
    }

    // 判断物品是否为任意一件海神装备
    public static boolean isWeatherArmor(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.is(WEATHER_HELMET) || stack.is(WEATHER_CHESTPLATE)
                        || stack.is(WEATHER_LEGGINGS) || stack.is(WEATHER_BOOTS));
    }

    private static boolean isWeatherArmor(ItemStack stack, Item expected) {
        return stack != null && !stack.isEmpty() && stack.is(expected);
    }

    private static void updateDyeColor(ItemStack stack, int targetColor) {
        if (stack == null || stack.isEmpty()) return;
        DyedItemColor current = stack.get(DataComponents.DYED_COLOR);
        if (current == null || current.rgb() != targetColor) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(targetColor));
        }
    }

    // 最大生命 modifier 管理：穿戴时添加，脱下时移除
    private static void applyHpModifier(AttributeInstance attr, Identifier id, boolean wearing, double amount) {
        AttributeModifier existing = attr.getModifier(id);
        if (wearing && existing == null) {
            attr.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        } else if (!wearing && existing != null) {
            attr.removeModifier(id);
        }
    }

    // 给三叉戟动态附加附魔（全套海神装备时触发）
    // 激流和忠诚互斥：水里/雨里给激流（冲刺），陆地给忠诚（可投掷返回）
    // 经验修补始终常驻。每一项单独标记，避免误删玩家原本的附魔
    private static void applyTridentEnchantments(Player player, ItemStack trident, boolean inWater) {
        var lookup = player.registryAccess().lookup(Registries.ENCHANTMENT).orElse(null);
        if (lookup == null) return;
        ItemEnchantments existing = trident.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(existing);
        CustomData customData = trident.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        boolean changed = false;

        // 1. 状态切换时移除不需要的附魔（仅移除模组加的）
        //    水里→陆地：移除激流；陆地→水里：移除忠诚
        if (!inWater && tag.getBoolean("poseidon_added_riptide").orElse(false)) {
            Holder<net.minecraft.world.item.enchantment.Enchantment> holder = lookup.get(Enchantments.RIPTIDE).orElse(null);
            if (holder != null && mutable.getLevel(holder) > 0) {
                mutable.set(holder, 0);
                changed = true;
            }
            tag.remove("poseidon_added_riptide");
        }
        if (inWater && tag.getBoolean("poseidon_added_loyalty").orElse(false)) {
            Holder<net.minecraft.world.item.enchantment.Enchantment> holder = lookup.get(Enchantments.LOYALTY).orElse(null);
            if (holder != null && mutable.getLevel(holder) > 0) {
                mutable.set(holder, 0);
                changed = true;
            }
            tag.remove("poseidon_added_loyalty");
        }

        // 2. 添加当前需要的附魔（如果还没有）
        // 经验修补 - 始终需要
        changed |= tryAddEnchant(mutable, tag, lookup, Enchantments.MENDING, "poseidon_added_mending");
        // 激流或忠诚（根据水状态互斥）
        if (inWater) {
            changed |= tryAddEnchant(mutable, tag, lookup, Enchantments.RIPTIDE, "poseidon_added_riptide");
        } else {
            changed |= tryAddEnchant(mutable, tag, lookup, Enchantments.LOYALTY, "poseidon_added_loyalty");
        }

        if (changed) {
            trident.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
            tag.putBoolean("poseidon_dynamic_enchants", true);
            trident.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    // 尝试添加附魔：如果没有则加，并打上标记
    private static boolean tryAddEnchant(ItemEnchantments.Mutable mutable, CompoundTag tag,
            net.minecraft.core.HolderLookup<net.minecraft.world.item.enchantment.Enchantment> lookup,
            ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, String flagKey) {
        Holder<net.minecraft.world.item.enchantment.Enchantment> holder = lookup.get(key).orElse(null);
        if (holder == null) return false;
        if (mutable.getLevel(holder) < 1) {
            mutable.set(holder, 1);
            tag.putBoolean(flagKey, true);
            return true;
        }
        return false;
    }

    // 从三叉戟移除所有模组动态附魔（仅移除 poseidon_added_<name> 标记为 true 的项）
    // 玩家原本就有的同名附魔绝不会被触碰
    private static void removeTridentEnchantments(Player player, ItemStack trident) {
        CustomData customData = trident.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        if (!tag.getBoolean("poseidon_dynamic_enchants").orElse(false)) return;
        var lookup = player.registryAccess().lookup(Registries.ENCHANTMENT).orElse(null);
        if (lookup == null) return;
        ItemEnchantments existing = trident.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(existing);
        boolean changed = false;
        // 三项附魔都可能需要移除：经验修补、激流、忠诚
        changed |= tryRemoveEnchant(mutable, tag, lookup, Enchantments.MENDING, "poseidon_added_mending");
        changed |= tryRemoveEnchant(mutable, tag, lookup, Enchantments.RIPTIDE, "poseidon_added_riptide");
        changed |= tryRemoveEnchant(mutable, tag, lookup, Enchantments.LOYALTY, "poseidon_added_loyalty");
        if (changed) {
            trident.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        }
        // 所有标记都清空了，移除总标记
        if (!tag.getBoolean("poseidon_added_mending").orElse(false)
                && !tag.getBoolean("poseidon_added_riptide").orElse(false)
                && !tag.getBoolean("poseidon_added_loyalty").orElse(false)) {
            tag.remove("poseidon_dynamic_enchants");
        }
        // tag 有变化时写回
        if (changed || !tag.getBoolean("poseidon_dynamic_enchants").orElse(false)) {
            trident.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    // 尝试移除附魔：仅当标记为模组添加时才移除
    private static boolean tryRemoveEnchant(ItemEnchantments.Mutable mutable, CompoundTag tag,
            net.minecraft.core.HolderLookup<net.minecraft.world.item.enchantment.Enchantment> lookup,
            ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, String flagKey) {
        if (!tag.getBoolean(flagKey).orElse(false)) return false;
        Holder<net.minecraft.world.item.enchantment.Enchantment> holder = lookup.get(key).orElse(null);
        if (holder != null && mutable.getLevel(holder) > 0) {
            mutable.set(holder, 0);
        }
        tag.remove(flagKey);
        return true;
    }

    // 颁发成就
    private static void awardAdvancement(ServerLevel level, ServerPlayer player, String id) {
        if (level.getServer() == null) return;
        var advancement = level.getServer().getAdvancements().get(
                Identifier.fromNamespaceAndPath(MOD_ID, id));
        if (advancement == null) {
            LOGGER.warn("[海神] 成就 {} 未找到，无法颁发给 {}", id, player.getName().getString());
            return;
        }
        player.getAdvancements().award(advancement, "unlock");
        LOGGER.info("[海神] 已颁发成就 {} 给 {}", id, player.getName().getString());
    }

    // 给海神装备添加绑定诅咒
    private static void applyBindingCurse(Player player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        var lookup = player.registryAccess().lookup(Registries.ENCHANTMENT).orElse(null);
        if (lookup == null) return;
        var key = Enchantments.BINDING_CURSE;
        Holder<net.minecraft.world.item.enchantment.Enchantment> holder = lookup.get(key).orElse(null);
        if (holder == null) return;
        ItemEnchantments existing = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (existing.getLevel(holder) >= 1) return;
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(existing);
        mutable.set(holder, 1);
        stack.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
    }

    // ===== 海神辅助方法 =====

    // 从玩家背包+盔甲槽里**没收**海神装备和三叉戟。返回是否有没收发生
    // 仅在"服务器上有海神 且 目标玩家不是海神"时调用
    public static boolean stripPoseidonItems(Player player) {
        if (player == null) return false;
        boolean found = false;
        int stripped = 0;
        // 1. 盔甲槽
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            ItemStack s = player.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            if (isWeatherArmor(s) || s.is(Items.TRIDENT)) {
                player.setItemSlot(slot, ItemStack.EMPTY);
                found = true;
                stripped++;
            }
        }
        // 2. 主/副手
        if (isWeatherArmor(player.getMainHandItem()) || player.getMainHandItem().is(Items.TRIDENT)) {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            found = true;
            stripped++;
        }
        if (isWeatherArmor(player.getOffhandItem()) || player.getOffhandItem().is(Items.TRIDENT)) {
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
            found = true;
            stripped++;
        }
        // 3. 背包主格子（不含盔甲/手；Inventory.HOTBAR_SIZE=9 + INVENTORY_SIZE=27 = 36）
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (isWeatherArmor(s) || s.is(Items.TRIDENT)) {
                inv.setItem(i, ItemStack.EMPTY);
                found = true;
                stripped++;
            }
        }
        if (found) {
            LOGGER.info("[海神] 从 {} 身上没收 {} 件海神装备/三叉戟（海神仍在，该玩家非海神）",
                    player.getName().getString(), stripped);
        }
        return found;
    }

    // 检测玩家是否为海神（已获得 poseidon_return 成就 且 未陨落）
    //   陨落（POSEIDON_FALLEN）优先级最高：死亡一次就永久（本次服务器会话）失去海神身份，
    //   即使成就本身还在也不恢复（服务器重启后陨落标记清空，可重新争夺海神之位）
    public static boolean isPoseidon(Player player) {
        if (player == null) return false;
        UUID id = player.getUUID();
        if (POSEIDON_FALLEN.contains(id)) return false; // 已陨落，直接否决
        if (POSEIDON_PLAYERS.contains(id)) return true;
        if (player instanceof ServerPlayer sp && hasPoseidonAdvancement(sp)) {
            POSEIDON_PLAYERS.add(id);
            return true;
        }
        return false;
    }

    // 实际查成就（Join 事件和缓存 miss 时调用）
    public static boolean hasPoseidonAdvancement(ServerPlayer player) {
        if (player.level() == null || !(player.level() instanceof ServerLevel sl) || sl.getServer() == null) return false;
        var adv = sl.getServer().getAdvancements().get(
                Identifier.fromNamespaceAndPath(MOD_ID, "poseidon_return"));
        if (adv == null) return false;
        return player.getAdvancements().getOrStartProgress(adv).isDone();
    }

    // 判断实体是否为"水生生物"：按注册 ID 字符串匹配（避免 26.2 类名/包路径变动）
    //   - 鱼类、鱿鱼、海豚、海龟、螃蟹、axolotl、蝌蚪 等 mojang 定义的水生物
    //   - Drowned、Guardian、ElderGuardian（水生敌对）
    public static boolean isWaterCreature(Entity entity) {
        if (entity == null) return false;
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return false;
        String name = id.getPath();
        // 水生动物
        if (name.equals("cod") || name.equals("salmon") || name.equals("tropical_fish")
                || name.equals("pufferfish") || name.equals("tadpole")
                || name.equals("axolotl") || name.equals("squid") || name.equals("glow_squid")
                || name.equals("dolphin") || name.equals("turtle")
                || name.equals("crab") || name.equals("sea_turtle")) return true;
        // 水生敌对
        if (name.equals("drowned") || name.equals("guardian") || name.equals("elder_guardian")) return true;
        // 通过 MobCategory 兜底：WATER_AMBIENT / WATER_CREATURE 分类
        MobCategory cat = entity.getType().getCategory();
        return cat == MobCategory.WATER_AMBIENT || cat == MobCategory.WATER_CREATURE || cat == MobCategory.AXOLOTLS;
    }

    // 【身份判定专用：宽松】只要玩家"此刻正穿着齐 4 件海神甲"就算海神身份
    // 用于 Mixin 目标拦截 / 事件保护判定，不要求一直手持三叉戟；
    // 成为海神的门槛（首次登顶/复位）仍然是"4 件 + 手持三叉戟"，在 tick 集齐装备判定中另写。
    // 零状态依赖，不受 POSEIDON_PLAYERS 缓存、成就、陨落标记影响 → 绝对不会误判普通玩家。
    public static boolean isWearingPoseidonGear(Player player) {
        if (player == null) return false;
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        boolean h = helmet != null && !helmet.isEmpty() && helmet.is(WEATHER_HELMET);
        boolean c = chest != null && !chest.isEmpty() && chest.is(WEATHER_CHESTPLATE);
        boolean l = legs != null && !legs.isEmpty() && legs.is(WEATHER_LEGGINGS);
        boolean b = boots != null && !boots.isEmpty() && boots.is(WEATHER_BOOTS);
        return h && c && l && b; // 身份判定：只看 4 件齐不齐，不看手持
    }

    // 海神保护判定：玩家是海神（缓存/成就）AND 此刻穿着 4 件海神甲
    //   - isPoseidon 排除陨落者（POSEIDON_FALLEN）和普通玩家（无成就）
    //   - isWearingPoseidonGear 确保此刻确实穿着全套，防止海神脱甲后仍被保护
    //   - 两者 AND → 未成神玩家穿四件套不会被保护，海神脱甲也不会被保护
    public static boolean isPoseidonProtected(Player player) {
        return isPoseidon(player) && isWearingPoseidonGear(player);
    }

    // 海神召唤水生友军：20 格内水生生物的 target 改为受害者（类似狗协助主人）
    //   额外在 WATER_ALLY_UNTIL 中写 30 秒放行窗口，Mixin/tick 检测到后不会对
    //   "Mob 攻击非海神目标"做任何 cancel/清理，保证协助期内 Mob 始终锁定 victim
    public static void summonWaterAllyAssist(Player poseidon, LivingEntity victim, ServerLevel level) {
        if (victim == null || victim.isDeadOrDying() || !victim.isAlive()) return;
        if (isWaterCreature(victim)) return; // 不鼓励互殴
        long until = System.currentTimeMillis() + 30_000L; // 30 秒协助期
        List<Mob> allWaterMobs = level.getEntitiesOfClass(Mob.class,
                poseidon.getBoundingBox().inflate(20.0), PoseidonMod::isWaterCreature);
        for (Mob mob : allWaterMobs) {
            if (mob == victim) continue;
            if (mob.isDeadOrDying() || !mob.isAlive()) continue;
            // 标记友军放行窗口（内存 Map，重启清空；写 UUID，跨线程安全）
            WATER_ALLY_UNTIL.put(mob.getUUID(), until);
            // 设置目标 + 仇恨标记
            if (mob instanceof PathfinderMob pm) {
                pm.setTarget(victim);
                pm.setAggressive(true);
                pm.setLastHurtByMob(victim);
            } else {
                mob.setTarget(victim);
                mob.setAggressive(true);
                mob.setLastHurtByMob(victim);
            }
        }
    }

    // 检测 Mob 是否仍处于"友军协助期"（协助攻击海神指定目标的 30 秒放行窗口内）
    //   顺便清理 3 分钟前的过期键，避免 Map 无限增长
    public static boolean isInAllyAssistWindow(Mob mob) {
        if (mob == null) return false;
        long now = System.currentTimeMillis();
        // 每 1000 次调用左右做一次批量清理过期（3 分钟之前的都清）
        if (Math.floorMod(now, 1000L) == 0L) {
            long cutoff = now - 180_000L;
            WATER_ALLY_UNTIL.entrySet().removeIf(e -> e.getValue() < cutoff);
        }
        Long until = WATER_ALLY_UNTIL.get(mob.getUUID());
        return until != null && until > now;
    }

    // 服务器上是否存在任何海神（供合成锁定 Mixin 调用）
    public static boolean hasAnyPoseidon() {
        return !POSEIDON_PLAYERS.isEmpty();
    }
}
