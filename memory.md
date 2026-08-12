# amod 开发笔记（踩坑记录）

> 每次踩坑或学到新知识就记录在这里，避免重复犯错。

---

## 1. Mixin 注入 Player.drop 失败（26.2）

### 错误用法
```java
// 1.20.x 的签名（三个参数）
@Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/Entity;", ...)
```

### 正确用法（26.2）
```java
// 26.2 的签名（两个参数，返回 ItemEntity）
@Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;", ...)
```

### 教训
- 26.2 中 `Player.drop` 从 `(ItemStack, boolean, boolean) → Entity` 变为 `(ItemStack, boolean) → ItemEntity`
- Mixin 报错信息：`could not find any targets matching 'drop(...)' in Player`
- **用 `javap` 查方法签名**：`javap -p -cp <jar> net.minecraft.world.entity.player.Player`

---

## 2. Mixin HEAD 注入时物品还在背包里

### 问题
`@At("HEAD")` 注入 `Player.drop` 时，stack 还没从背包移除，`remaining` 包含 stack 本身，`remaining <= 0` 永远不成立。

### 正确判断
```java
// HEAD 时 remaining 包含 stack 本身
// 判断"丢掉这组后是否归零"：remaining <= stack.getCount()
if (remaining <= stack.getCount()) {
    // 最后一把
}
```

---

## 3. Mixin 拦截 Player.drop 完全不触发（26.2）

### 问题
Mixin 成功注入（日志无报错），但按 Q 丢弃物品时 `amod_onDrop` 方法**根本没被调用**。

### 原因
26.2 中按 Q 丢弃物品的代码路径不经过 `Player.drop()`，而是直接操作 Inventory + 创建 ItemEntity。即使 Mixin 方法签名正确，也不会被触发。

### 最终解决方案：放弃 Mixin，改用 ServerEntityEvents.ENTITY_LOAD
不拦截"丢弃动作"，而是监听"掉落物生成"（事后拦截）：
```java
ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
    if (!(entity instanceof ItemEntity itemEntity)) return;
    if (world.isClientSide()) return;
    ItemStack stack = itemEntity.getItem();
    if (!stack.is(Items.TRIDENT)) return;

    Entity owner = itemEntity.getOwner();   // 丢弃者
    if (!(owner instanceof Player player)) return;
    if (!isPoseidon(player)) return;

    // 掉落物已生成，此时背包里的是"剩余"的
    int remaining = 0;
    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
        ItemStack s = player.getInventory().getItem(i);
        if (s.is(Items.TRIDENT)) remaining += s.getCount();
    }

    if (remaining <= 0) {
        // 最后一把被丢了 → 摧毁掉落物 + 还给玩家
        itemEntity.discard();
        player.getInventory().add(stack.copy());
    }
});
```

### 验证结果
- 日志输出 `[海神] 拦截三叉戟丢弃，已还给 Player173`，共 62 次拦截
- 三叉戟被还回背包后如果继续按住 Q 会循环丢弃→拦截→还回，属正常行为
- 功能确认成功

### 教训
- 26.2 中 `Player.drop(ItemStack, boolean)` 不是按 Q 丢弃的唯一入口
- **当 Mixin 不触发时，换思路**：不拦截动作本身，改为监听结果（掉落物生成）
- `ItemEntity.getOwner()` 返回丢弃者（thrower），可用于判断是谁丢的

---

## 4. ServerEntityEvents 包路径（26.2）

### 错误
```java
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityEvents; // 不存在！
```

### 正确
```java
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents; // 在 lifecycle 包下
```

### 教训
- 26.2 的 Fabric API 中，`ServerEntityEvents` 从 `entity.event.v1` 移到了 `event.lifecycle.v1`
- `ServerEntityCombatEvents`、`ServerLivingEntityEvents`、`ServerPlayerEvents` 仍在 `entity.event.v1`
- **查 Fabric API jar 确认包路径**：`jar tf fabric-api-*.jar | Select-String "ServerEntity"`

---

## 5. Mixin 日志导致 AI 异常

### 问题
在 `TargetGoal.start()` 和 `canContinueToUse()` 中对每次调用都打 INFO 日志，导致水生生物不主动攻击、溺尸不扔三叉戟。

### 原因
每 tick 对每只生物调用，几只生物每秒上百条日志同步写磁盘，阻塞主线程。

### 解决
Mixin 中只在拦截时打日志，放行时零日志零开销。

---

## 6. 身份判定逻辑

### 三种判定方法
| 方法 | 逻辑 | 用途 |
|------|------|------|
| `isPoseidon(player)` | 查成就/缓存，陨落者=false | 合成锁定、陨落检测 |
| `isWearingPoseidonGear(player)` | 只看4件甲 | 被 isPoseidonProtected 调用 |
| `isPoseidonProtected(player)` | isPoseidon AND isWearingGear | 仇恨拦截、伤害保护 |

### 教训
- 不要用 OR 逻辑（`isPoseidon OR isWearingGear`），否则陨落海神有成就但脱甲仍被保护
- 不要用单一方法覆盖所有场景

---

## 7. 26.2 类名变更

| 旧版（1.20.x） | 26.2 |
|----------------|------|
| `TrackTargetGoal` | `TargetGoal` |
| `ActiveTargetGoal` | `NearestAttackableTargetGoal` |
| `ResourceLocation` | `Identifier` |
| `ServerEntityEvents` 在 `entity.event.v1` | 在 `event.lifecycle.v1` |

---

## 8. 查 Minecraft 源码方法签名

```powershell
# 查某个类的方法列表
& "C:\Program Files\Microsoft\jdk-25.0.4.7-hotspot\bin\javap.exe" -p -cp "C:\Users\Lxsh1203\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged-deobf\26.2\minecraft-merged-deobf-26.2.jar" net.minecraft.world.entity.player.Player
```

## 9. 查 Fabric API 内部类路径

```powershell
# 列出 fabric-api jar 中的子 jar
& "C:\Program Files\Microsoft\jdk-25.0.4.7-hotspot\bin\jar.exe" tf "fabric-api-*.jar" | Select-String "entity-event"

# 解压子 jar 查看类列表
& jar xf fabric-api-*.jar "META-INF/jars/fabric-entity-events-v1-*.jar"
& jar tf "META-INF/jars/fabric-entity-events-v1-*.jar" | Select-String "Server"
```
