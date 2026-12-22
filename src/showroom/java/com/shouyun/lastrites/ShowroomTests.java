package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.shouyun.lastrites.CoffinBlock.*;

@GameTestHolder(LastRites.MODID)
@PrefixGameTestTemplate(false)
public final class ShowroomTests {
    @GameTest(template = "motion_test")
    public static void ritualSiteSpacing(GameTestHelper test) {
        var level = test.getLevel();
        var sets = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var sites = sets.get(LastRites.id("ritual_sites"));
        var structures = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        for (String name : java.util.List.of("graveyard", "mourning_hall", "mortuary")) {
            var structure = structures.get(LastRites.id(name));
            var owners = sets.stream().filter(set -> set.structures().stream()
                    .anyMatch(e -> e.structure().value() == structure)).toList();
            test.assertTrue(owners.size() == 1 && owners.getFirst() == sites, "Independent grid: " + name);
        }
        var grid = (RitualSites.Placement) sites.placement();
        var state = level.getChunkSource().getGeneratorState();
        var villages = sets.getHolderOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.VILLAGES);
        var outposts = sets.getHolderOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.PILLAGER_OUTPOSTS);
        var portals = sets.getHolderOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.RUINED_PORTALS);
        var swampHuts = sets.getHolderOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.SWAMP_HUTS);
        int allowed = 0;
        for (int x = -16; x < 16; x++) for (int z = -16; z < 16; z++) {
            var pos = grid.getPotentialStructureChunk(level.getSeed(), x * grid.spacing(), z * grid.spacing());
            if (!grid.isStructureChunk(state, pos.x, pos.z)) continue;
            test.assertTrue(!state.hasStructureChunkInRange(villages, pos.x, pos.z, 10), "Village exclusion failed");
            test.assertTrue(!state.hasStructureChunkInRange(outposts, pos.x, pos.z, 4), "Outpost exclusion failed");
            test.assertTrue(!state.hasStructureChunkInRange(portals, pos.x, pos.z, 4), "Ruined portal exclusion failed");
            test.assertTrue(!state.hasStructureChunkInRange(swampHuts, pos.x, pos.z, 4), "Swamp hut exclusion failed");
            allowed++;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                var next = grid.getPotentialStructureChunk(level.getSeed(), (x+dx)*grid.spacing(), (z+dz)*grid.spacing());
                test.assertTrue(Math.max(Math.abs(pos.x-next.x), Math.abs(pos.z-next.z)) >= 10, "Sites too close");
            }
        }
        test.assertTrue(allowed > 0 && allowed < 1024, "Expected viable and excluded sites");
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void attackHands(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var anchor = test.absolutePos(new BlockPos(10,1,10));
        player.moveTo(anchor.getX()+.5,anchor.getY(),anchor.getZ()+.5,180,0);
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        var off = net.minecraft.world.InteractionHand.OFF_HAND;
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var target = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(),10,1,6);
        var sword = new ItemStack(items.get(LastRites.id("cash_sword")));
        player.setItemInHand(main,sword);
        player.setItemInHand(off,new ItemStack(net.minecraft.world.item.Items.SHIELD));
        test.assertTrue(sword.use(test.getLevel(),player,main).getResult()==net.minecraft.world.InteractionResult.PASS
                && sword.getDamageValue()==0 && target.getHealth()==20,"Sword took precedence over the shield");
        player.setShiftKeyDown(true);
        sword.use(test.getLevel(),player,main);
        test.assertTrue(target.getHealth()==11 && sword.getDamageValue()==1,"Cross must apply exactly one hit");
        player.setShiftKeyDown(false);
        player.setItemInHand(main,ItemStack.EMPTY);
        var seal = new ItemStack(items.get(LastRites.id("talisman")));
        player.setItemInHand(off,seal);
        seal.use(test.getLevel(),player,off);
        var flight = CorpseSeal.state(target);
        test.assertTrue(flight!=null && flight.origin().x<player.getX(),"Seal started at the wrong hand");
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void dodgedStrike(GameTestHelper test) {
        for (int z=3;z<=15;z++) test.setBlock(new BlockPos(5,0,z),Blocks.STONE);
        var mob=test.spawn(LastRites.JIANGSHI.get(),5,1,5);
        var target=test.spawnWithNoFreeWill(EntityType.PIG,5,1,6);
        mob.setTarget(target);
        test.runAfterDelay(3, () -> {
            test.assertTrue(mob.isAggressive(),"Strike never started");
            target.moveTo(target.getX(),target.getY(),target.getZ()+8);
        });
        test.runAfterDelay(Jiangshi.STRIKE_WINDUP+4, () -> {
            test.assertTrue(target.getHealth()==target.getMaxHealth(),"Lunge damaged a target outside reach");
            test.succeed();
        });
    }

    @GameTest(template = "motion_test")
    public static void jiangshiAttack(GameTestHelper test) {
        for (int x = 2; x <= 9; x++)
            for (int z = 2; z <= 9; z++) test.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var mob = test.spawn(LastRites.JIANGSHI.get(), 5, 1, 5);
        var target = test.spawnWithNoFreeWill(EntityType.PIG, 5, 1, 6);
        mob.setTarget(target);
        test.runAfterDelay(3, () -> test.assertTrue(target.getHealth() == target.getMaxHealth(), "Hit before reach"));
        test.succeedWhen(() -> test.assertTrue(target.getHealth() < target.getMaxHealth(), "No melee hit"));
    }

    @GameTest(template = "motion_test")
    public static void animationLifecycle(GameTestHelper test) {
        int swords = 0;
        for (var item : LastRites.HANDHELD) {
            if (item.get() instanceof RitualSword sword) {
                ItemStack stack = new ItemStack(sword);
                test.assertTrue(stack.is(ItemTags.SWORDS) && stack.isDamageableItem(), sword.name);
                swords++;
            }
        }
        test.assertTrue(swords == 12, "Expected six materials for each blade");
        var world = test.getLevel();
        int variants = 0;
        for (var entry : LastRites.DECOR) {
            if (!(entry.get() instanceof CoffinBlock block)) continue;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos base = new BlockPos(3 + 5 * variants, 1, 3 + 5 * dir.get2DDataValue());
                BlockPos anchor = test.absolutePos(base);
                var state = block.defaultBlockState().setValue(FACING, dir);
                world.setBlockAndUpdate(anchor, state);
                block.setPlacedBy(world, anchor, state, null, new ItemStack(block));
                test.assertTrue(world.getBlockEntity(anchor) instanceof CoffinEntity, "Missing anchor");
                check(test, block, dir, anchor, Lid.CLOSED);
                test.useBlock(block.offset(base, dir, block.count - 1, 1));
                test.useBlock(base);
                check(test, block, dir, anchor, Lid.OPENING);
                test.runAfterDelay(17, () -> {
                    check(test, block, dir, anchor, Lid.OPEN);
                    test.useBlock(block.offset(base, dir, 2, 1));
                    check(test, block, dir, anchor, Lid.CLOSING);
                });
                test.runAfterDelay(32, () -> {
                    check(test, block, dir, anchor, Lid.CLOSED);
                    test.useBlock(base);
                    world.removeBlock(block.offset(anchor, dir, 3, 1), false);
                });
                test.runAfterDelay(49, () -> {
                    for (int i = 0; i < block.count; i++)
                        test.assertTrue(world.isEmptyBlock(block.offset(anchor, dir, i, 1)), "Orphaned section");
                    test.assertTrue(world.getBlockEntity(anchor) == null, "Orphaned renderer");
                });
            }
            variants++;
        }
        test.assertTrue(variants == 5, "Expected five coffins");
        test.runAfterDelay(50, test::succeed);
    }

    @GameTest(template = "motion_test")
    public static void occupiedCoffin(GameTestHelper test) {
        var world = test.getLevel();
        var block = (CoffinBlock)LastRites.DECOR.stream().map(e -> e.get()).filter(CoffinBlock.class::isInstance).findFirst().orElseThrow();
        var base = new BlockPos(6, 1, 6);
        var anchor = test.absolutePos(base);
        var state = block.defaultBlockState().setValue(FACING, Direction.NORTH);
        world.setBlockAndUpdate(anchor, state);
        block.setPlacedBy(world, anchor, state, null, new ItemStack(block));
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.useBlock(base);
        test.runAfterDelay(16, () -> {
            test.useBlock(base.south(2), player);
            test.assertTrue(player.getVehicle() instanceof CoffinRest, "No rest mount");
            test.useBlock(base);
            check(test, block, Direction.NORTH, anchor, Lid.OPEN);
            player.stopRiding();
        });
        test.runAfterDelay(20, () -> {
            test.assertTrue(world.getEntitiesOfClass(CoffinRest.class, new net.minecraft.world.phys.AABB(anchor).inflate(3)).isEmpty(), "Mount leaked");
            test.useBlock(base);
        });
        test.runAfterDelay(35, () -> {
            check(test, block, Direction.NORTH, anchor, Lid.CLOSED);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(LastRites.EGG.get(), 2));
            test.useBlock(base.east(), player);
            check(test, block, Direction.NORTH, anchor, Lid.OPENING);
            test.assertTrue(player.getMainHandItem().getCount() == 1, "Egg count");
        });
        test.runAfterDelay(53, () -> {
            var actors = world.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(anchor).inflate(3));
            test.assertTrue(actors.size() == 1 && actors.getFirst().rising(), "Missing rise");
            test.useBlock(base);
            check(test, block, Direction.NORTH, anchor, Lid.OPEN);
            var actor = actors.getFirst();
            test.runAfterDelay(35, () -> {
                test.assertTrue(!actor.rising() && actor.getZ() < anchor.getZ() + .3, "Failed to leap forward");
                test.succeed();
            });
        });
    }

    @GameTest(template = "motion_test")
    public static void interruptedRest(GameTestHelper test) {
        var world = test.getLevel();
        var block = (CoffinBlock)LastRites.DECOR.stream().map(e -> e.get()).filter(CoffinBlock.class::isInstance).findFirst().orElseThrow();
        for (var dir : Direction.Plane.HORIZONTAL) {
            var base = new BlockPos(4 + dir.get2DDataValue() * 5, 1, 7);
            var anchor = test.absolutePos(base);
            var state = block.defaultBlockState().setValue(FACING, dir);
            world.setBlockAndUpdate(anchor, state);
            block.setPlacedBy(world, anchor, state, null, new ItemStack(block));
            test.useBlock(base);
            var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            test.runAfterDelay(17, () -> {
                var pillow = block.offset(base, dir, 5, 1);
                test.useBlock(pillow, player);
                test.assertTrue(player.getVehicle() instanceof CoffinRest && player.getVehicle().getDirection() == dir,
                        "Rest direction " + dir);
                var other = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                test.useBlock(pillow, other);
                test.assertTrue(!other.isPassenger(), "Two occupants");
                world.removeBlock(block.offset(anchor, dir, 1, 1), false);
            });
            test.runAfterDelay(21, () -> test.assertTrue(!player.isPassenger(), "Player stuck after removal"));
        }
        test.runAfterDelay(23, test::succeed);
    }

    @GameTest(template = "motion_test")
    public static void ritualItems(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        int offerings = 0;
        for (var entry : LastRites.HANDHELD) {
            var stack = new ItemStack(entry.get());
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, stack);
            if (entry.get() instanceof Offering item) {
                var result = item.use(test.getLevel(), player, hand);
                test.assertTrue(result.getResult().consumesAction() && stack.getCount() == 1
                        && player.getCooldowns().isOnCooldown(item), item.name);
                offerings++;
            } else if (entry.get() instanceof RitualSword sword) {
                var pig = test.spawnWithNoFreeWill(EntityType.PIG, 4, 1, 4);
                sword.postHurtEnemy(stack, pig, player);
                test.assertTrue(stack.getDamageValue() == 1, "Lost normal durability behavior");
            }
        }
        test.assertTrue(offerings == 5, "Expected five animated offerings");
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void targetedArts(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var at = test.absolutePos(new BlockPos(10,1,10));
        player.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,180,5);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var bystander = test.spawnWithNoFreeWill(EntityType.PIG,10,1,7);
        var behind = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(),10,1,13);
        int tested = 0;
        for (var entry : LastRites.HANDHELD) {
            var item = entry.get();
            if (!(item instanceof RitualSword) && !(item instanceof Offering)) continue;
            if (item instanceof RitualSword) player.getCooldowns().removeCooldown(item);
            var art = RitualCombat.Art.of(item instanceof RitualSword s ? s.name : ((Offering)item).name);
            var target = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(),10,1,6);
            var stack = new ItemStack(item);
            player.setItemInHand(hand,stack);
            item.use(test.getLevel(),player,hand);
            int instant = art == RitualCombat.Art.TALISMAN ? 0 : art.damage;
            test.assertTrue(target.getHealth() == target.getMaxHealth()-instant, "Damage " + art);
            if (item instanceof RitualSword) test.assertTrue(stack.getDamageValue()==1,"Durability " + art);
            if (art == RitualCombat.Art.TALISMAN) test.assertTrue(CorpseSeal.state(target)!=null && !CorpseSeal.bound(target),"Expected flight");
            if (art == RitualCombat.Art.PAPER) test.assertTrue(target.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),"Missing glow");
            if (art == RitualCombat.Art.BANKNOTE) test.assertTrue(target.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS),"Missing weakness");
            target.invulnerableTime = 0;
            item.use(test.getLevel(),player,hand);
            test.assertTrue(target.getHealth() == target.getMaxHealth()-instant, "Cooldown " + art);
            target.discard();
            tested++;
        }
        test.assertTrue(tested==17 && behind.getHealth()==behind.getMaxHealth()
                && bystander.getHealth()==bystander.getMaxHealth(),"Friendly or rear damage");
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void spellOcclusion(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = test.absolutePos(new BlockPos(10,1,10));
        player.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,180,0);
        var mob = test.spawnWithNoFreeWill(EntityType.ZOMBIE,10,1,6);
        test.setBlock(new BlockPos(10,2,8),Blocks.STONE);
        test.assertTrue(RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.JOSS)==0,"Wall bypass");
        test.setBlock(new BlockPos(10,2,8),Blocks.AIR);
        test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(),12,1,6);
        test.assertTrue(RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.JOSS)==2
                && mob.getHealth()<mob.getMaxHealth(),"Fan or vanilla zombie missed");
        test.succeed();
    }

    @GameTest(template = "motion_test", timeoutTicks = 190)
    public static void flightBurnRelease(GameTestHelper test) {
        for(int x=5;x<15;x++) for(int z=4;z<15;z++) test.setBlock(new BlockPos(x,0,z),Blocks.STONE);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = test.absolutePos(new BlockPos(10,1,10));
        player.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,180,0);
        var mob = test.spawn(LastRites.JIANGSHI.get(),10,1,6);
        mob.setNoAi(true);
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        var pig = test.spawnWithNoFreeWill(EntityType.PIG,10,1,7);
        test.assertTrue(RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.TALISMAN)==1,"Launch failed");
        test.runAfterDelay(5, () -> test.assertTrue(mob.getHealth()==20 && !CorpseSeal.bound(mob),"Early hit"));
        test.runAfterDelay(15, () -> {
            test.assertTrue(CorpseSeal.bound(mob) && mob.getHealth()==14,"Seal missed");
            mob.setLastHurtByMob(null);
            mob.setNoAi(false);
            mob.setTarget(pig);
            var locked = mob.position();
            test.runAfterDelay(82, () -> {
                test.assertTrue(CorpseSeal.bound(mob) && CorpseSeal.state(mob).left(mob)<=CorpseSeal.BURN,"Missing burn");
                test.assertTrue(mob.position().distanceTo(locked)<.01 && pig.getHealth()==pig.getMaxHealth(),"Moved or attacked while sealed");
                test.assertTrue(RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.TALISMAN)==0,"Stacked seal");
            });
        });
        test.runAfterDelay(115, () -> test.assertTrue(CorpseSeal.state(mob)==null && !mob.isNoAi(),"Failed to release"));
        test.runAfterDelay(119, () -> test.succeedWhen(() -> test.assertTrue(pig.getHealth()<pig.getMaxHealth(),"No attack after release")));
    }

    @GameTest(template = "motion_test", timeoutTicks = 155)
    public static void vanillaSeal(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = test.absolutePos(new BlockPos(10,1,10));
        player.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,180,0);
        var mob = test.spawnWithNoFreeWill(EntityType.ZOMBIE,10,1,6);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.TALISMAN);
        test.runAfterDelay(3, () -> test.setBlock(new BlockPos(10,2,8),Blocks.STONE));
        test.runAfterDelay(15, () -> {
            test.assertTrue(mob.getHealth()==mob.getMaxHealth() && CorpseSeal.state(mob)==null,"Flight through wall");
            test.setBlock(new BlockPos(10,2,8),Blocks.AIR);
            RitualCombat.cast(test.getLevel(),player,RitualCombat.Art.TALISMAN);
        });
        test.runAfterDelay(33, () -> test.assertTrue(CorpseSeal.bound(mob),"Vanilla missed"));
        test.runAfterDelay(132, () -> {
            test.assertTrue(mob.isNoAi() && CorpseSeal.state(mob)==null,"Original NoAI changed");
            test.succeed();
        });
    }

    private static void check(GameTestHelper test, CoffinBlock block, Direction facing, BlockPos anchor, Lid lid) {
        for (int i = 0; i < block.count; i++) {
            var state = test.getLevel().getBlockState(block.offset(anchor, facing, i, 1));
            test.assertTrue(state.is(block) && state.getValue(PART) == i && state.getValue(FACING) == facing
                    && state.getValue(LID) == lid, block.name + " " + facing + " #" + i + " expected " + lid);
        }
    }

    @GameTest(template = "graveyard")
    public static void cleanseGraveyard(GameTestHelper test) {
        var center = new BlockPos(7,5,7);
        var world = test.getLevel();
        var pos = test.absolutePos(center);
        test.assertTrue(world.getBlockEntity(pos) instanceof GraveShrine.Heart, "No shrine");
        GraveShrine.summon(world,pos,(GraveShrine.Heart)world.getBlockEntity(pos));
        var wave = world.getEntitiesOfClass(Jiangshi.class,new net.minecraft.world.phys.AABB(pos).inflate(5));
        test.assertTrue(wave.size()==2 && wave.stream().allMatch(Jiangshi::rising),"Missing wave");
        GraveShrine.summon(world,pos,(GraveShrine.Heart)world.getBlockEntity(pos));
        test.assertTrue(world.getEntitiesOfClass(Jiangshi.class,new net.minecraft.world.phys.AABB(pos).inflate(5)).size()==2,"Wave cap");
        for (var rotation : net.minecraft.world.level.block.Rotation.values()) {
            var stone = world.getBlockState(test.absolutePos(new BlockPos(2,5,4)));
            test.assertTrue(stone.rotate(rotation).getValue(DecorBlock.FACING)==rotation.rotate(Direction.NORTH),"Stone rotation");
        }
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(test.absolutePos(new BlockPos(6,5,2)));
        test.assertTrue(!chest.isEmpty(), "Missing supplies");
        var crypt = (net.minecraft.world.level.block.entity.ChestBlockEntity)world.getBlockEntity(test.absolutePos(new BlockPos(7,4,12)));
        test.assertTrue(crypt != null && !crypt.isEmpty(), "Missing crypt chest under graveyard coffin");
        test.assertTrue(!net.minecraft.world.level.block.ChestBlock.isChestBlockedAt(world, test.absolutePos(new BlockPos(7,4,12))),
                "Graveyard under-coffin chest is blocked");
        test.assertTrue(world.getBlockEntity(test.absolutePos(new BlockPos(6,5,12))) instanceof CoffinEntity gce && gce.isHaunted(),
                "Graveyard coffin should be haunted");
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id("ingot")),1);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
        test.useBlock(center,player);
        test.assertTrue(stack.getCount()==1 && world.getBlockState(pos).is(LastRites.SHRINE.get()), "Premature offering");
        stack.grow(1);
        test.useBlock(center,player);
        test.assertTrue(stack.isEmpty() && world.getBlockState(pos).is(Blocks.SEA_LANTERN), "Offering failed");
        test.assertTrue(world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2)).stream().anyMatch(e ->
                e.getItem().getItem() instanceof RitualSword blade && blade.name.equals("cash_sword")), "Missing reward");
        test.succeed();
    }

    @GameTest(template = "motion_test", timeoutTicks = 120)
    public static void propFunctions(GameTestHelper test) {
        var world = test.getLevel();
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var off = net.minecraft.world.InteractionHand.OFF_HAND;

        int propCount = (int) LastRites.HANDHELD.stream().filter(e -> e.get() instanceof RitualProp).count();
        test.assertTrue(propCount == 16, "Expected 16 RitualProp items, got " + propCount);

        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var origin = test.absolutePos(new BlockPos(10, 1, 10));
        player.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 180, 0);

        // 1. Instruments: suona, bell, gong, cymbals, drum, wooden_fish
        var skel = test.spawnWithNoFreeWill(EntityType.SKELETON, 10, 1, 7);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 200, 0));
        player.setHealth(14f);

        for (String inst : new String[]{"suona", "bell", "gong", "cymbals", "drum", "wooden_fish"}) {
            var stack = new ItemStack(items.get(LastRites.id(inst)));
            player.setItemInHand(hand, stack);
            var res = stack.use(world, player, hand);
            test.assertTrue(res.getResult().consumesAction(), "Instrument failed: " + inst);
        }
        test.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST), "Suona strength");
        test.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE), "Drum resistance");
        test.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), "Cymbals cleanse");
        test.assertTrue(player.getHealth() > 14f, "Wooden fish heal");
        test.assertTrue(skel.getHealth() < skel.getMaxHealth() && skel.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS),
                "Instruments should hit & debuff UNDEAD tag skeleton");
        skel.discard();

        // 2. Compass, mirror, banner, staff
        var mob = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(), 10, 1, 7);
        for (String tool : new String[]{"compass", "mirror", "banner", "staff"}) {
            var stack = new ItemStack(items.get(LastRites.id(tool)));
            player.setItemInHand(hand, stack);
            test.assertTrue(stack.use(world, player, hand).getResult().consumesAction(), "Tool failed: " + tool);
        }
        test.assertTrue(mob.getHealth() < mob.getMaxHealth() && mob.isOnFire(), "Mirror + staff should damage & ignite");
        mob.discard();

        // 3. Rice cleanses poison & hurts jiangshi; Blood weakens & returns glass bottle
        var mob2 = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(), 10, 1, 7);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200, 0));
        var rice = new ItemStack(items.get(LastRites.id("rice")), 2);
        player.setItemInHand(hand, rice);
        rice.use(world, player, hand);
        test.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.POISON) && rice.getCount() == 1
                && mob2.getHealth() == 14f, "Rice failed");

        mob2.invulnerableTime = 0;
        var blood = new ItemStack(items.get(LastRites.id("blood")), 1);
        player.setItemInHand(hand, blood);
        blood.use(world, player, hand);
        test.assertTrue(blood.isEmpty() && mob2.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                && player.getInventory().countItem(net.minecraft.world.item.Items.GLASS_BOTTLE) >= 1, "Blood failed");
        mob2.discard();

        // 4. Cinnabar repairs offhand RitualSword
        var sword = new ItemStack(items.get(LastRites.id("sword")));
        sword.setDamageValue(40);
        player.setItemInHand(off, sword);
        var cinnabar = new ItemStack(items.get(LastRites.id("cinnabar")), 2);
        player.setItemInHand(hand, cinnabar);
        cinnabar.use(world, player, hand);
        test.assertTrue(sword.getDamageValue() == 5 && cinnabar.getCount() == 1, "Cinnabar blade consecration failed");
        player.setItemInHand(off, ItemStack.EMPTY);

        // 5. Ink box quick line creates an active ink line
        int beforeLines = RitualWorld.activeLineCount(world);
        var ink = new ItemStack(items.get(LastRites.id("ink_box")));
        player.setItemInHand(hand, ink);
        ink.use(world, player, hand);
        test.assertTrue(RitualWorld.activeLineCount(world) == beforeLines + 1, "Ink line not created");

        // 6. Coffin nail seals & locks coffin, sneak empty-hand unseals & refunds nail
        var coffin = (CoffinBlock) LastRites.DECOR.stream().map(e -> e.get()).filter(CoffinBlock.class::isInstance).findFirst().orElseThrow();
        var cBase = new BlockPos(4, 1, 4);
        var cAnchor = test.absolutePos(cBase);
        var cState = coffin.defaultBlockState().setValue(FACING, Direction.NORTH);
        world.setBlockAndUpdate(cAnchor, cState);
        coffin.setPlacedBy(world, cAnchor, cState, null, new ItemStack(coffin));
        var nail = new ItemStack(items.get(LastRites.id("nail")), 2);
        player.setItemInHand(hand, nail);
        test.useBlock(cBase, player);
        test.assertTrue(nail.getCount() == 1 && ((CoffinEntity) world.getBlockEntity(cAnchor)).isSealed(), "Coffin not sealed");
        player.setItemInHand(hand, ItemStack.EMPTY);
        test.useBlock(cBase, player);
        check(test, coffin, Direction.NORTH, cAnchor, Lid.CLOSED);
        player.setShiftKeyDown(true);
        test.useBlock(cBase, player);
        player.setShiftKeyDown(false);
        test.assertTrue(!((CoffinEntity) world.getBlockEntity(cAnchor)).isSealed(), "Coffin failed to unseal");

        // 7. Brazier burns paper offering; Incense burner lights incense
        var bBase = new BlockPos(12, 1, 10);
        test.setBlock(bBase, blocks.get(LastRites.id("brazier")).defaultBlockState());
        var joss = new ItemStack(items.get(LastRites.id("joss")), 2);
        player.setItemInHand(hand, joss);
        player.removeEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
        test.useBlock(bBase, player);
        test.assertTrue(joss.getCount() == 1 && player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "Brazier burn failed");

        var iBase = new BlockPos(13, 1, 10);
        test.setBlock(iBase, blocks.get(LastRites.id("incense_burner")).defaultBlockState());
        var incense = new ItemStack(items.get(LastRites.id("incense")), 2);
        player.setItemInHand(hand, incense);
        test.useBlock(iBase, player);
        test.assertTrue(incense.getCount() == 1 && RitualWorld.isIncenseLit(world, test.absolutePos(iBase)), "Incense burner failed");

        test.succeed();
    }

    @GameTest(template = "mourning_hall")
    public static void mourningHallChest(GameTestHelper test) {
        var world = test.getLevel();
        var coffinPos = test.absolutePos(new BlockPos(7, 6, 9));
        test.assertTrue(world.getBlockEntity(coffinPos) instanceof CoffinEntity ce && ce.isHaunted(),
                "Missing haunted coffin anchor in mourning hall");
        var photoPos = test.absolutePos(new BlockPos(8, 6, 6));
        var tabletPos = test.absolutePos(new BlockPos(7, 6, 6));
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        test.assertTrue(world.getBlockState(photoPos).is(blocks.get(LastRites.id("photo"))),
                "Memorial portrait should be visible on the front altar");
        test.assertTrue(world.getBlockEntity(photoPos) instanceof PhotoEntity pe,
                "Missing PhotoEntity on mourning hall portrait");
        var pe = (PhotoEntity) world.getBlockEntity(photoPos);
        pe.setOwnerByName("Steve", null);
        test.assertTrue(pe.owner() != null && pe.ownerName().equals("Steve"), "Portrait owner not set");
        var pSaved = pe.saveWithFullMetadata(world.registryAccess());
        var pReloaded = new PhotoEntity(photoPos, world.getBlockState(photoPos));
        pReloaded.loadWithComponents(pSaved, world.registryAccess());
        test.assertTrue(pReloaded.owner() != null && pReloaded.ownerName().equals("Steve"), "Portrait owner lost on reload");
        pe.setOwnerByName("", null);
        test.assertTrue(pe.owner() == null, "Portrait failed to reset to default");
        test.assertTrue(world.getBlockState(tabletPos).is(blocks.get(LastRites.id("tablet"))),
                "Spirit tablet should be visible on the front altar");
        for (int cx : new int[]{7, 8}) {
            var chestPos = test.absolutePos(new BlockPos(cx, 5, 10));
            var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) world.getBlockEntity(chestPos);
            test.assertTrue(chest != null && !chest.isEmpty(), "Missing under-coffin chest loot at x=" + cx);
            test.assertTrue(!net.minecraft.world.level.block.ChestBlock.isChestBlockedAt(world, chestPos),
                    "Mourning hall under-coffin chest is blocked at x=" + cx);
        }
        test.succeed();
    }

    @GameTest(template = "motion_test", timeoutTicks = 100)
    public static void taoistAndDeathGrave(GameTestHelper test) {
        var world = test.getLevel();
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;

        // 1. Taoist villager profession & trades
        var villager = test.spawnWithNoFreeWill(EntityType.VILLAGER, 4, 1, 4);
        villager.setVillagerData(villager.getVillagerData().setProfession(TaoistVillager.TAOIST.get()).setLevel(1));
        test.assertTrue(!villager.getOffers().isEmpty(), "Taoist villager has no trades");

        // 2. Villager death spawns a haunted gravestone that raises a Jiangshi when overdue
        for (int x = 8; x <= 12; x++)
            for (int z = 8; z <= 12; z++) test.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var victim = test.spawnWithNoFreeWill(EntityType.VILLAGER, 10, 1, 10);
        victim.hurt(world.damageSources().genericKill(), 100f);

        BlockPos gravePos = null;
        for (int dx = -2; dx <= 2 && gravePos == null; dx++) {
            for (int dz = -2; dz <= 2 && gravePos == null; dz++) {
                BlockPos cand = test.absolutePos(new BlockPos(10 + dx, 1, 10 + dz));
                if (world.getBlockEntity(cand) instanceof GravestoneEntity) gravePos = cand;
            }
        }
        test.assertTrue(gravePos != null, "Villager death did not place a gravestone");
        var ge = (GravestoneEntity) world.getBlockEntity(gravePos);
        test.assertTrue(ge.isHaunted(), "Death gravestone should start haunted");

        // Trigger delayed Jiangshi emergence directly via GravestoneEntity.trySummonJiangshi
        boolean summoned = GravestoneEntity.trySummonJiangshi(world, gravePos, world.getBlockState(gravePos));
        test.assertTrue(summoned, "Haunted gravestone failed to summon Jiangshi");
        var spawned = world.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(gravePos).inflate(4));
        test.assertTrue(!spawned.isEmpty() && spawned.getFirst().rising(), "Spawned Jiangshi not rising");

        var mourner=test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var cloth=new ItemStack(net.minecraft.world.item.Items.WHITE_CARPET,2);
        Burial.collect(world,ge,mourner,cloth);
        test.assertTrue(!ge.collected && cloth.getCount()==2 && ge.bodyId!=null,"Grave duplicated physical body");
        var body=(Corpse)world.getEntity(ge.bodyId);
        test.assertTrue(body!=null && body.physics.villager && body.ownerId().equals(victim.getUUID()),"Missing villager body");
        mourner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,cloth);
        body.interact(mourner,net.minecraft.world.InteractionHand.MAIN_HAND);
        body.interact(mourner,net.minecraft.world.InteractionHand.MAIN_HAND);
        test.assertTrue(body.isRemoved() && cloth.getCount()==1,"Double wrap");
        test.assertTrue(ge.collected && !ge.playerGrave() &&
                mourner.getInventory().countItem(LastRites.REMAINS.get())==1,"Villager remains");
        ge.setHaunted(true);
        // 3. Incense pacifies the gravestone & player drops claim works
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ge.addItem(new ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        test.assertTrue(ge.hasItems(), "Gravestone did not store item");
        BlockPos relGrave = new BlockPos(gravePos.getX() - test.absolutePos(BlockPos.ZERO).getX(),
                gravePos.getY() - test.absolutePos(BlockPos.ZERO).getY(),
                gravePos.getZ() - test.absolutePos(BlockPos.ZERO).getZ());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        test.useBlock(relGrave, player);
        test.assertTrue(!ge.hasItems() && !ge.isHaunted()
                && player.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) == 3,
                "Claiming gravestone items failed");

        // Re-haunt and pacify via incense
        ge.setHaunted(true);
        var inc = new ItemStack(items.get(LastRites.id("incense")), 2);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, inc);
        test.useBlock(relGrave, player);
        test.assertTrue(!ge.isHaunted(), "Incense failed to pacify haunted gravestone");

        // 4. Custom gravestone engraving & NBT persistence
        ge.setInscription(java.util.List.of("先祖之墓", "永垂不朽", "", ""), true, 1);
        test.assertTrue(ge.hasInscription() && ge.isVertical() && ge.inkColor() == 1
                && ge.inscription()[0].equals("先祖之墓") && ge.inscription()[1].equals("永垂不朽"),
                "Gravestone inscription not stored");
        var saved = ge.saveWithFullMetadata(world.registryAccess());
        var reloaded = new GravestoneEntity(gravePos, world.getBlockState(gravePos));
        reloaded.loadWithComponents(saved, world.registryAccess());
        test.assertTrue(reloaded.hasInscription() && reloaded.isVertical() && reloaded.inkColor() == 1
                && reloaded.inscription()[0].equals("先祖之墓"), "Gravestone inscription lost across NBT reload");
        test.succeed();
    }

    @GameTest(template = "motion_test", timeoutTicks = 90)
    public static void coffinLidFromInsideAndHaunted(GameTestHelper test) {
        var world = test.getLevel();
        var block = (CoffinBlock) LastRites.DECOR.stream().map(e -> e.get()).filter(CoffinBlock.class::isInstance).findFirst().orElseThrow();
        var base = new BlockPos(6, 1, 6);
        var anchor = test.absolutePos(base);
        var state = block.defaultBlockState().setValue(FACING, Direction.NORTH);
        world.setBlockAndUpdate(anchor, state);
        block.setPlacedBy(world, anchor, state, null, new ItemStack(block));
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);

        // Open coffin, lie down, then close lid from inside while staying mounted
        test.useBlock(base, player);
        test.runAfterDelay(16, () -> {
            test.useBlock(base.south(2), player);
            test.assertTrue(player.getVehicle() instanceof CoffinRest, "Failed to lie in coffin");
            // Lying player clicks coffin to close lid
            test.useBlock(base, player);
            check(test, block, Direction.NORTH, anchor, Lid.CLOSING);
        });
        test.runAfterDelay(30, () -> {
            check(test, block, Direction.NORTH, anchor, Lid.CLOSED);
            test.assertTrue(player.getVehicle() instanceof CoffinRest, "Closing lid ejected resting player");
            // Lying player clicks closed coffin to reopen lid
            test.useBlock(base, player);
            check(test, block, Direction.NORTH, anchor, Lid.OPENING);
        });
        test.runAfterDelay(46, () -> {
            check(test, block, Direction.NORTH, anchor, Lid.OPEN);
            player.stopRiding();
            // Test haunted coffin day vs night emergence
            var hBase = new BlockPos(12, 1, 6);
            var hAnchor = test.absolutePos(hBase);
            world.setBlockAndUpdate(hAnchor, state);
            block.setPlacedBy(world, hAnchor, state, null, new ItemStack(block));
            var ce = (CoffinEntity) world.getBlockEntity(hAnchor);
            ce.setHaunted(true);

            long prevTime = world.getDayTime();
            // Daytime: must NOT emerge
            world.setDayTime(6000);
            world.updateSkyBrightness();
            test.assertTrue(!block.tryNightEmergence(world, hAnchor, world.getBlockState(hAnchor), ce),
                    "Haunted coffin should not emerge during daytime");
            test.assertTrue(world.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(hAnchor).inflate(4)).isEmpty(),
                    "Haunted coffin spawned Jiangshi during daytime");

            // Nighttime: MUST open lid & spawn rising Jiangshi
            world.setDayTime(18000);
            world.updateSkyBrightness();
            test.assertTrue(block.tryNightEmergence(world, hAnchor, world.getBlockState(hAnchor), ce),
                    "Haunted coffin failed to trigger at night");
            var mobs = world.getEntitiesOfClass(Jiangshi.class, new net.minecraft.world.phys.AABB(hAnchor).inflate(4));
            test.assertTrue(mobs.size() == 1 && mobs.getFirst().rising(), "Haunted coffin failed to spawn Jiangshi at night");
            check(test, block, Direction.NORTH, hAnchor, Lid.OPENING);
            world.setDayTime(prevTime);
            world.updateSkyBrightness();

            // Verify all 78 mod recipes loaded cleanly
            long modRecipes = world.getRecipeManager().getRecipes().stream()
                    .filter(r -> r.id().getNamespace().equals(LastRites.MODID)).count();
            test.assertTrue(modRecipes >= 78, "Expected at least 78 lastrites recipes, found " + modRecipes);
            test.succeed();
        });
    }

    @GameTest(template = "motion_test", timeoutTicks = 60)
    public static void costumeSetBonuses(GameTestHelper test) {
        var world = test.getLevel();
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var origin = test.absolutePos(new BlockPos(8, 1, 8));
        player.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0, 0);

        // 1. Taoist 2pc cooldown reduction & +20% damage to undead
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(items.get(LastRites.id("taoist_helmet"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(items.get(LastRites.id("taoist_chestplate"))));
        test.assertTrue(CostumeSystem.count(player, "taoist") == 2 && CostumeSystem.scaleCooldown(player, 20) == 16,
                "Taoist 2pc count or cooldown scaling failed");
        var jiangshi = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(), 8, 1, 6);
        RitualCombat.hurtRitual(world, player, jiangshi, 5f);
        test.assertTrue(Math.abs(jiangshi.getHealth() - 14f) < 0.01f,
                "Taoist 2pc should deal +20% damage to undead (expected 14 HP, got " + jiangshi.getHealth() + ")");

        // 2. Official 4pc blocks unprovoked Jiangshi targeting (while still allowing provoked retaliation)
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(items.get(LastRites.id("official_helmet"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(items.get(LastRites.id("official_chestplate"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(items.get(LastRites.id("official_leggings"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(items.get(LastRites.id("official_boots"))));
        test.assertTrue(CostumeSystem.has4(player, "official"), "Official 4pc not detected");
        var unprovoked = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(), 10, 1, 6);
        unprovoked.setTarget(player);
        test.assertTrue(unprovoked.getTarget() != player, "Official 4pc failed to prevent unprovoked undead aggro");
        jiangshi.setTarget(player);
        test.assertTrue(jiangshi.getTarget() == player, "Official 4pc should still allow provoked undead to retaliate");
        unprovoked.discard();
        jiangshi.discard();

        // 3. Mourning 2pc scales ritual duration and range
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(items.get(LastRites.id("mourning_helmet"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(items.get(LastRites.id("mourning_chestplate"))));
        test.assertTrue(CostumeSystem.scaleRitualDuration(player, 100) == 150
                && CostumeSystem.scaleRitualRange(player, 8.0) == 11.0, "Mourning 2pc scaling failed");

        // 4. Burial 4pc Feign Death survives lethal blow
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(items.get(LastRites.id("burial_helmet"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(items.get(LastRites.id("burial_chestplate"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(items.get(LastRites.id("burial_leggings"))));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(items.get(LastRites.id("burial_boots"))));
        player.hurt(world.damageSources().magic(), 50f);
        test.assertTrue(player.isAlive() && player.getHealth() == 2.0f
                && player.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY),
                "Burial 4pc Feign Death failed to save player");

        // 5. Jiangshi burns in direct daytime sunlight
        long savedTime = world.getDayTime();
        world.setDayTime(6000);
        world.updateSkyBrightness();
        var sunTarget = test.spawnWithNoFreeWill(LastRites.JIANGSHI.get(), 12, 1, 8);
        // Fix the vanilla random sunlight roll without changing the production burn chance.
        sunTarget.getRandom().setSeed(5184L);
        for (int i = 0; i < 60 && !sunTarget.isOnFire(); i++) {
            sunTarget.aiStep();
        }
        test.assertTrue(sunTarget.isOnFire(), "Jiangshi failed to catch fire in daytime sunlight");
        sunTarget.discard();
        world.setDayTime(savedTime);
        world.updateSkyBrightness();
        test.succeed();
    }

    private static ItemStack ritualStack(String id) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(LastRites.id(id)));
    }

    @GameTest(template = "mortuary")
    public static void mortuaryAndPaper(GameTestHelper t) {
        var level = t.getLevel();
        for (int x : new int[]{3,13}) for (int z : new int[]{6,10,14}) {
            var at = t.absolutePos(new BlockPos(x,5,z));
            t.assertTrue(level.getBlockEntity(at) instanceof CoffinEntity c && c.isHaunted()==(z==10), "Mortuary anchor");
            check(t,(CoffinBlock)level.getBlockState(at).getBlock(),Direction.NORTH,at,Lid.CLOSED);
        }
        var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(t.absolutePos(new BlockPos(12,5,6)));
        t.assertTrue(chest!=null && !chest.isEmpty(),"No supplies");
        var p = t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var base = new BlockPos(7,5,17);
        var at = t.absolutePos(base);
        p.moveTo(at.getX(),at.getY(),at.getZ()-1,0,0);
        var pigment = ritualStack("cinnabar");
        pigment.setCount(2);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,pigment);
        t.useBlock(base.above(),p);
        t.useBlock(base.east(3),p);
        var box = new net.minecraft.world.phys.AABB(at).inflate(5);
        t.assertTrue(pigment.isEmpty() && level.isEmptyBlock(at) && level.isEmptyBlock(at.above())
                && level.getEntitiesOfClass(Effigy.class,box).size()==2,"Awakening");
        var other = t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        other.moveTo(p.position());
        var death = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(other,level.damageSources().generic());
        Effigy.sacrifice(death);
        t.assertTrue(!death.isCanceled(),"Foreign doll");
        p.hurt(level.damageSources().generic(),50);
        t.assertTrue(p.isAlive() && p.getHealth()==6 && level.getEntitiesOfClass(Effigy.class,box).size()==1,"Single sacrifice");
        t.succeed();
    }

    @GameTest(template = "motion_test")
    public static void carryAndBury(GameTestHelper t) {
        var level = t.getLevel();
        var first = t.makeMockServerPlayerInLevel();
        var second = t.makeMockServerPlayerInLevel();
        var pos = new BlockPos(5,1,6);
        var at = t.absolutePos(pos);
        var block = (CoffinBlock)net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(LastRites.id("coffin_red"));
        level.setBlockAndUpdate(at,block.defaultBlockState());
        block.setPlacedBy(level,at,block.defaultBlockState(),null,new ItemStack(block));
        ((CoffinEntity)level.getBlockEntity(at)).setSealed(true);
        first.moveTo(at.getX()+1,at.getY(),at.getZ()-1,0,0);
        second.moveTo(at.getX()+1,at.getY(),at.getZ()+4,0,0);
        first.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ritualStack("bier"));
        second.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ritualStack("bier"));
        t.useBlock(pos,first);
        t.assertTrue(!level.isEmptyBlock(at),"Solo lift");
        t.useBlock(pos.south(2),second);
        var carts=level.getEntitiesOfClass(Procession.class,new net.minecraft.world.phys.AABB(at).inflate(4));
        t.assertTrue(carts.size()==1 && level.isEmptyBlock(at) && level.isEmptyBlock(at.south(2).east()),"Lift");
        var cart=carts.getFirst();
        var passenger=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        passenger.startRiding(cart,true);
        Procession.music(level,second);
        var end=at.east(8);
        for(int i=0;i<6;i++) level.setBlockAndUpdate(block.offset(end,Direction.NORTH,i,1).below(),Blocks.STONE.defaultBlockState());
        for (int x=1;x<=8;x++) {
            first.moveTo(at.getX()+1+x,at.getY(),at.getZ()+4,0,0);
            second.moveTo(at.getX()+1+x,at.getY(),at.getZ()-1,0,0);
            cart.tick();
            t.assertTrue(Math.abs(cart.getX()-at.getX()-1-x)<.01,"Carrier tracking");
        }
        level.setBlockAndUpdate(end.east(),Blocks.STONE.defaultBlockState());
        t.assertTrue(!cart.land(level,second) && !cart.isRemoved(),"Obstructed placement");
        level.removeBlock(end.east(),false);
        t.assertTrue(cart.land(level,second) && cart.isRemoved(),"Set down");
        t.assertTrue(passenger.getVehicle() instanceof CoffinRest,"Passenger not returned");
        check(t,block,Direction.NORTH,end,Lid.CLOSED);
        var ce=(CoffinEntity)level.getBlockEntity(end);
        t.assertTrue(ce.isSealed() && ce.delivered,"Sealed delivery");
        level.setBlockAndUpdate(end.north(),net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(LastRites.id("stone")).defaultBlockState());
        var incense=ritualStack("incense");
        var mourner=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Procession.finish(level,end,mourner,incense);
        t.assertTrue(!ce.delivered && incense.isEmpty(),"Offering");
        second.discard();
        first.discard();
        t.succeed();
    }

    @GameTest(template = "motion_test")
    public static void escortBell(GameTestHelper t) {
        var p=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var at=t.absolutePos(new BlockPos(10,1,10));
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,180,0);
        var mob=t.spawn(LastRites.JIANGSHI.get(),10,1,6);
        mob.setNoAi(true);
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        for(int z=4;z<12;z++) t.setBlock(new BlockPos(10,0,z),Blocks.STONE);
        mob.escort.toggle(p);
        t.assertTrue(!mob.escort.canUse(),"Unsealed recruitment");
        t.assertTrue(RitualCombat.cast(t.getLevel(),p,RitualCombat.Art.TALISMAN)==1,"Launch");
        t.runAfterDelay(15,()->{
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ritualStack("bell"));
            mob.mobInteract(p,net.minecraft.world.InteractionHand.MAIN_HAND);
            t.assertTrue(mob.escort.canUse() && !CorpseSeal.bound(mob),"Recruitment");
            Escort.ring(t.getLevel(),p);
            var tag=mob.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            t.assertTrue(tag.getBoolean("Halted") && tag.getUUID("Leader").equals(p.getUUID()),"Halt");
            mob.escort.toggle(p);
            t.assertTrue(!mob.escort.canUse(),"Dismissal");
            t.succeed();
        });
    }

    private static void put(GameTestHelper t, BlockPos pos, String id) {
        var b=(DecorBlock)net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(LastRites.id(id));
        var base=t.absolutePos(pos);
        t.getLevel().setBlockAndUpdate(base,b.defaultBlockState());
        b.setPlacedBy(t.getLevel(),base,b.defaultBlockState(),null,new ItemStack(b));
    }

    @GameTest(template="motion_test")
    public static void shelteredBed(GameTestHelper t) {
        var level=t.getLevel();
        var pos=new BlockPos(10,3,10);
        var base=t.absolutePos(pos);
        var p=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(base.getX()+1,base.getY(),base.getZ(),0,0);
        for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) t.setBlock(pos.offset(x,-1,z),Blocks.STONE);
        t.setBlock(pos.south(),Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING,Direction.NORTH));
        t.setBlock(pos,Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING,Direction.NORTH)
                .setValue(net.minecraft.world.level.block.BedBlock.PART,net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        for(Direction dir:Direction.Plane.HORIZONTAL) t.setBlock(pos.relative(dir,3).above(),Blocks.OAK_PLANKS);
        t.setBlock(pos.above(3),Blocks.OAK_PLANKS);
        for(int i=0;i<6;i++) t.setBlock(pos.offset(i-3,0,4),Blocks.OAK_LEAVES);
        for(int i=0;i<4;i++) t.setBlock(pos.offset(i-2,0,-4),Blocks.WATER);
        put(t,pos.west(2),"paper_boat");
        put(t,pos.east(2),"paper_lotus");
        put(t,pos.north(2),"paper_pagoda");
        var r=FengShui.read(level,base);
        t.assertTrue(r.water() && r.green() && r.blessing()==2,"Garden "+r);
        t.assertTrue(base.equals(FengShui.nearestBed(level,p.blockPosition())),"No home");
        FengShui.bless(level,p);
        t.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)
                && p.hasEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED),"Home blessings");
        t.setBlock(pos.above(3),Blocks.AIR);
        p.removeAllEffects();
        FengShui.bless(level,p);
        t.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED),"Missing roof");
        t.succeed();
    }

    @GameTest(template="motion_test")
    public static void burialCycle(GameTestHelper t) {
        var level=t.getLevel();
        var p=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos=new BlockPos(9,1,9);
        var base=t.absolutePos(pos);
        var stone=pos.west(3);
        put(t,stone,"stone");
        var g=(GravestoneEntity)level.getBlockEntity(t.absolutePos(stone));
        g.setupDeath("Test",java.util.UUID.randomUUID(),level.getGameTime(),6000);
        g.addItem(new ItemStack(net.minecraft.world.item.Items.DIAMOND));
        var cloth=new ItemStack(net.minecraft.world.item.Items.WHITE_CARPET,2);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,cloth);
        t.useBlock(stone.above(),p);
        t.useBlock(stone,p);
        var savedGrave=new GravestoneEntity(g.getBlockPos(),g.getBlockState());
        savedGrave.loadWithComponents(g.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
        t.assertTrue(savedGrave.collected && savedGrave.playerGrave() && savedGrave.hasItems(),"Reopened grave");
        t.assertTrue(g.collected && cloth.getCount()==1 && g.hasItems() && !g.isHaunted(),"One shroud, preserve loot");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        t.useBlock(stone,p);
        t.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND)==1,"Grave claim");
        put(t,pos,"coffin_pine");
        var b=(CoffinBlock)level.getBlockState(base).getBlock();
        var c=(CoffinEntity)level.getBlockEntity(base);
        var stack=p.getInventory().removeItem(p.getInventory().findSlotMatchingItem(
                p.getInventory().items.stream().filter(i->i.is(LastRites.REMAINS.get())).findFirst().orElseThrow()),1);
        Burial.insert(level,base,p,stack,false);
        t.assertTrue(!stack.isEmpty(),"Closed coffin took remains");
        for(int i=0;i<6;i++) level.setBlockAndUpdate(b.offset(base,Direction.NORTH,i,1),
                b.defaultBlockState().setValue(PART,i).setValue(LID,Lid.OPEN));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
        t.useBlock(pos.south(2),p);
        t.assertTrue(!c.remains.isEmpty() && stack.isEmpty(),"Insert");
        var copy=new CoffinEntity(base,c.getBlockState());
        copy.loadWithComponents(c.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
        t.assertTrue(!copy.remains.isEmpty(),"Save");
        for(int i=0;i<6;i++) {
            var part=b.offset(base,Direction.NORTH,i,1);
            level.setBlockAndUpdate(part,b.defaultBlockState().setValue(PART,i));
            if(i!=5) level.setBlockAndUpdate(part.above(),Blocks.DIRT.defaultBlockState());
        }
        long old=level.getDayTime();
        var rule=level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING);
        boolean saved=rule.get();
        try {
            rule.set(true,level.getServer());
            level.setDayTime(18000);
            level.updateSkyBrightness();
            Burial.ring(level,base.above(),p,false);
            t.assertTrue(!c.remains.isEmpty(),"Incomplete burial");
            level.setBlockAndUpdate(b.offset(base,Direction.NORTH,5,1).above(),Blocks.DIRT.defaultBlockState());
            for(int i=0;i<5;i++) t.setBlock(pos.offset(-2+i,1,-2),Blocks.SOUL_SAND);
            put(t,pos.east(3).above(2),"paper_gate");
            put(t,pos.west(2).above(2),"paper_sedan");
            put(t,pos.north(4).above(2),"grave");
            Burial.ring(level,base.above(),p,true);
            t.assertTrue(!c.remains.isEmpty(),"Survey consumed remains");
            Burial.ring(level,base.above(),p,false);
            Burial.ring(level,base.above(),p,false);
            var mobs=level.getEntitiesOfClass(Jiangshi.class,new net.minecraft.world.phys.AABB(base).inflate(5));
            t.assertTrue(c.remains.isEmpty() && mobs.size()==1 && CorpseKind.of(mobs.getFirst())==CorpseKind.KING,
                    "Single king "+FengShui.read(level,base.above(2))+" mobs "+mobs.size()+" day="+level.isDay()+" difficulty="+level.getDifficulty()+" remains="+c.remains);
        } finally {
            rule.set(saved,level.getServer());
            level.setDayTime(old);
            level.updateSkyBrightness();
        }
        t.succeed();
    }

    @GameTest(template="motion_test")
    public static void corpseGrades(GameTestHelper t) {
        int i=0;
        for (var k:CorpseKind.values()) {
            var mob=t.spawnWithNoFreeWill(k.type.get(),4+3*i,1,4);
            t.assertTrue(mob.getHealth()==k.health && CorpseKind.of(mob)==k,"Stats "+k);
            t.assertTrue(Burial.grade(20+20*i,false)==k && Burial.grade(10+20*i,true)==k,"Grade "+k);
            i++;
        }
        t.succeed();
    }

    @GameTest(template="motion_test")
    public static void bodyPhysics(GameTestHelper t) {
        var world=t.getLevel();
        var pos=t.absolutePos(new BlockPos(10,2,10));
        for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++) {
            world.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState());
            if (x==2) for(int y=0;y<4;y++) world.setBlockAndUpdate(pos.offset(x,y,z),Blocks.STONE.defaultBlockState());
        }
        var p=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        var body=Corpse.leave(world,p);
        t.assertTrue(body!=null && !body.physics.villager,"Player body");
        var rig=body.physics;
        for(int n=0;n<90;n++) rig.step(world,body);
        t.assertTrue(rig.sleeping() && rig.x[8].y<pos.getY()+.55,"Did not settle "+rig.x[8]+" sleeping="+rig.sleeping());
        for(int i=0;i<rig.x.length;i++) t.assertTrue(rig.x[i].y>=pos.getY()+rig.radius(i)-.002,"Floor collision "+i);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var before=rig.x[2];
        p.moveTo(pos.getX()-1,pos.getY(),before.z,0,0);
        body.interact(p,hand);
        t.assertTrue(!rig.sleeping() && rig.velocity[2].x>0,"Empty hand push");
        for(int n=0;n<45;n++) rig.step(world,body);
        p.setShiftKeyDown(true);
        body.interact(p,hand);
        t.assertTrue(rig.velocity[2].x<0,"Pull");
        for(int n=0;n<45;n++) rig.step(world,body);
        rig.impulse(new net.minecraft.world.phys.Vec3(.58,.14,0));
        for(int n=0;n<55;n++) {
            rig.step(world,body);
            for (int i=0;i<rig.x.length;i++) t.assertTrue(rig.x[i].x+rig.radius(i)<=pos.getX()+2.001,"Wall collision "+i);
        }
        t.assertTrue(rig.x[2].x>pos.getX()+1,"Did not slide");
        for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++)
            world.removeBlock(pos.offset(x,-1,z),false);
        for(int n=0;n<6;n++) rig.step(world,body);
        t.assertTrue(rig.x[2].y<pos.getY()-.3,"Suspended after floor removal");
        body.discard();
        t.succeed();
    }

    @GameTest(template="motion_test")
    public static void playerShroud(GameTestHelper t) {
        var level=t.getLevel();
        var pos=t.absolutePos(new BlockPos(10,1,10));
        for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++)
            level.setBlockAndUpdate(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState());
        var victim=t.makeMockServerPlayerInLevel();
        victim.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        victim.hurt(level.damageSources().genericKill(),1000);
        var bodies=level.getEntitiesOfClass(Corpse.class,new net.minecraft.world.phys.AABB(pos).inflate(3));
        t.assertTrue(bodies.size()==1,"Player death produced "+bodies.size()+" bodies");
        var body=bodies.getFirst();
        t.assertTrue(!body.physics.villager && body.ownerId().equals(victim.getUUID()),"Death identity");
        victim.discard();
        for(int n=0;n<50;n++) body.tick();
        var tag=body.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var copy=LastRites.CORPSE.get().create(level);
        copy.load(tag);
        t.assertTrue(copy.physics.x[8].distanceTo(body.physics.x[8])<.002 && copy.ownerId().equals(body.ownerId()),"Pose reload");
        body.discard();
        var survivor=t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        survivor.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1,0,0);
        survivor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(net.minecraft.world.item.Items.WHITE_CARPET));
        copy.interact(survivor,net.minecraft.world.InteractionHand.MAIN_HAND);
        var shroud=survivor.getInventory().items.stream().filter(it->it.is(LastRites.REMAINS.get())).findFirst().orElseThrow();
        var data=shroud.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        t.assertTrue(data.getBoolean("Player") && data.getUUID("Owner").equals(victim.getUUID()),"Owner on bundle");
        put(t,new BlockPos(6,1,6),"coffin_pine");
        var base=t.absolutePos(new BlockPos(6,1,6));
        var c=(CoffinEntity)level.getBlockEntity(base);
        var block=(CoffinBlock)c.getBlockState().getBlock();
        for(int i=0;i<6;i++) level.setBlockAndUpdate(block.offset(base,Direction.NORTH,i,1),
                block.defaultBlockState().setValue(PART,i).setValue(LID,Lid.OPEN));
        Burial.insert(level,base,survivor,shroud,false);
        t.assertTrue(!c.remains.isEmpty() && shroud.isEmpty(),"Shroud to coffin");
        t.succeed();
    }
    @GameTest(template = "motion_test")
    public static void bladeUpgrade(GameTestHelper test) {
        var level = test.getLevel();
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var template = new ItemStack(LastRites.BLADE_TEMPLATE.get());
        var ingot = new ItemStack(net.minecraft.world.item.Items.NETHERITE_INGOT);
        var vanilla = new ItemStack(net.minecraft.world.item.Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
        var type = net.minecraft.world.item.crafting.RecipeType.SMITHING;
        var recipes = level.getRecipeManager();
        var sharp = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        for (var holder : LastRites.HANDHELD) {
            if (!(holder.get() instanceof RitualSword blade)) continue;
            var base = new ItemStack(blade);
            base.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Test"));
            base.enchant(sharp, 3);
            base.setDamageValue(10);
            var input = new net.minecraft.world.item.crafting.SmithingRecipeInput(template, base, ingot);
            var recipe = recipes.getRecipeFor(type, input, level);
            test.assertTrue(recipes.getRecipeFor(type, new net.minecraft.world.item.crafting.SmithingRecipeInput(
                    vanilla, base, ingot), level).isEmpty(), "Vanilla template bypass");
            if (blade.getTier() != net.minecraft.world.item.Tiers.DIAMOND) {
                test.assertTrue(recipe.isEmpty(), "Wrong base accepted " + holder.getId());
                continue;
            }
            var output = recipe.orElseThrow().value().assemble(input, level.registryAccess());
            test.assertTrue(output.is(items.get(LastRites.id("netherite_" + blade.name))) &&
                    output.getMaxDamage() == 2031 && output.getDamageValue() == 10 &&
                    output.getHoverName().getString().equals("Test") && output.getEnchantmentLevel(sharp) == 3 &&
                    output.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT), "Bad upgrade " + holder.getId());
        }
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void ruinMusicDiscs(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        test.assertTrue(RuinMusic.DISCS.size() == 4, "Expected 4 ceremonial music discs");
        for (var track : RuinMusic.Track.values()) {
            ItemStack disc = new ItemStack(track.disc.get());
            var song = net.minecraft.world.item.JukeboxSong.fromStack(registries, disc);
            test.assertTrue(song.isPresent(), "Missing JukeboxSong for " + track.id);
            test.assertTrue(song.get().value().lengthInSeconds() > 60f, "Bad length for " + track.id);
            test.assertTrue(song.get().value().soundEvent().value() == track.sound.get(), "Sound mismatch for " + track.id);
        }
        test.succeed();
    }

    @GameTest(template = "motion_test")
    public static void ruinTrackerPersistence(GameTestHelper test) {
        var level = test.getLevel();
        var tracker = new RuinTracker();
        var posA = new net.minecraft.world.level.ChunkPos(12, -34);
        var posB = new net.minecraft.world.level.ChunkPos(-56, 78);
        test.assertTrue(!tracker.isCleared(posA), "Fresh chunk should not be cleared");
        tracker.markCleared(posA);
        test.assertTrue(tracker.isCleared(posA) && !tracker.isCleared(posB), "Cleared state mismatch");
        var tag = tracker.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var reloaded = RuinTracker.load(tag, level.registryAccess());
        test.assertTrue(reloaded.isCleared(posA) && !reloaded.isCleared(posB), "Cleared state lost across NBT save/load");
        test.succeed();
    }
}
